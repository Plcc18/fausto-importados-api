package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.audit.AuditAction;
import com.example.fausto_importados_api.audit.AuditDiff;
import com.example.fausto_importados_api.audit.AuditService;
import com.example.fausto_importados_api.concurrency.Transactions;
import com.example.fausto_importados_api.concurrency.Versions;
import com.example.fausto_importados_api.dto.priceranges.PriceRangesDetail;
import com.example.fausto_importados_api.dto.priceranges.PublicPriceRanges;
import com.example.fausto_importados_api.dto.priceranges.PublicPriceRanges.Range;
import com.example.fausto_importados_api.dto.validation.FieldChecks;
import com.example.fausto_importados_api.model.PriceRanges;
import com.example.fausto_importados_api.repository.PriceRangesRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/** Faixas de preço dos botões "Presente" e "Luxo". Só dizem o que a loja filtra: nunca mexem nos preços. */
@Service
public class PriceRangesService {

    /** Quanto a resposta pública fica em memória; também é o {@code max-age} dela. */
    public static final Duration TTL = Duration.ofSeconds(60);

    /** O que cabe em NUMERIC(10, 2). */
    private static final BigDecimal LIMIT = new BigDecimal("99999999.99");

    private record Entry(PublicPriceRanges ranges, Instant loadedAt) {

        // "antes de carregada" = o relógio voltou: não dá para confiar na validade
        boolean isFresh(Instant now) {
            return !now.isBefore(loadedAt) && now.isBefore(loadedAt.plus(TTL));
        }
    }

    private final PriceRangesRepository repository;
    private final Transactions transactions;
    private final Versions versions;
    private final AuditService audit;
    private final Clock clock;

    private volatile Entry entry;

    public PriceRangesService(
            PriceRangesRepository repository,
            Transactions transactions,
            Versions versions,
            AuditService audit,
            Clock clock
    ) {
        this.repository = repository;
        this.transactions = transactions;
        this.versions = versions;
        this.audit = audit;
        this.clock = clock;
    }

    // ───────────────────────────── loja ─────────────────────────────

    public PublicPriceRanges published() {
        Entry current = entry;
        if (current != null && current.isFresh(clock.instant())) {
            return current.ranges();
        }
        synchronized (this) { // uma consulta só, mesmo com muitas visitas chegando juntas
            Instant now = clock.instant();
            if (entry == null || !entry.isFresh(now)) {
                PriceRangesDetail detail = detail();
                entry = new Entry(new PublicPriceRanges(detail.gift(), detail.luxury()), now);
            }
            return entry.ranges();
        }
    }

    /** Chamar depois do commit. Sincronizado com a carga, que não pode guardar o que leu antes da alteração. */
    public synchronized void invalidate() {
        entry = null;
    }

    // ───────────────────────────── painel ─────────────────────────────

    public PriceRangesDetail detail() {
        return toDetail(repository.findById(PriceRanges.ID).orElseGet(PriceRangesService::defaults));
    }

    public PriceRangesDetail update(PriceRangesDetail input) {
        return transactions.run(() -> {
            PriceRanges ranges = repository.findByIdForUpdate(PriceRanges.ID).orElseGet(PriceRangesService::defaults);
            if (ranges.getVersion() != null) { // nulo = ainda não há linha gravada para comparar
                versions.check(input.version(), ranges.getVersion());
            }

            FieldChecks checks = new FieldChecks();
            Range gift = validate(checks, "gift", input.gift());
            Range luxury = validate(checks, "luxury", input.luxury());
            checks.throwIfInvalid();

            Map<String, Object> before = snapshot(ranges);
            ranges.setGiftMin(gift.min());
            ranges.setGiftMax(gift.max());
            ranges.setLuxuryMin(luxury.min());
            ranges.setLuxuryMax(luxury.max());
            ranges.setUpdatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
            PriceRanges saved = repository.saveAndFlush(ranges);

            Map<String, Object> changes = AuditDiff.diff(before, snapshot(saved));
            transactions.afterCommit(() -> {
                invalidate();
                audit.recordSuccess(AuditAction.PRICE_RANGES_UPDATED, "PRICE_RANGES", saved.getId(),
                        Map.of("changes", changes));
            });
            return toDetail(saved);
        });
    }

    private static Range validate(FieldChecks checks, String field, Range range) {
        BigDecimal min = range == null ? null : amount(checks, field + ".min", range.min());
        BigDecimal max = range == null ? null : amount(checks, field + ".max", range.max());
        if (range == null || (range.min() == null && range.max() == null)) {
            checks.reject(field + ".min", "Informe o mínimo ou o máximo.");
        } else if (min != null && max != null && min.compareTo(max) > 0) {
            checks.reject(field + ".max", "O máximo não pode ser menor que o mínimo.");
        }
        return new Range(min, max);
    }

    private static BigDecimal amount(FieldChecks checks, String field, BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0 || value.compareTo(LIMIT) > 0) {
            checks.reject(field, "Use um valor entre 0 e 99.999.999,99.");
            return null;
        }
        if (value.stripTrailingZeros().scale() > 2) {
            checks.reject(field, "Use no máximo 2 casas decimais.");
            return null;
        }
        return value;
    }

    /** Os valores que a loja usava antes desta configuração (os mesmos da V14). */
    private static PriceRanges defaults() {
        PriceRanges ranges = new PriceRanges();
        ranges.setGiftMin(BigDecimal.valueOf(20));
        ranges.setGiftMax(BigDecimal.valueOf(100));
        ranges.setLuxuryMin(BigDecimal.valueOf(200));
        return ranges;
    }

    private static PriceRangesDetail toDetail(PriceRanges ranges) {
        return new PriceRangesDetail(
                new Range(ranges.getGiftMin(), ranges.getGiftMax()),
                new Range(ranges.getLuxuryMin(), ranges.getLuxuryMax()),
                ranges.getVersion());
    }

    private static Map<String, Object> snapshot(PriceRanges ranges) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("giftMin", plain(ranges.getGiftMin()));
        snapshot.put("giftMax", plain(ranges.getGiftMax()));
        snapshot.put("luxuryMin", plain(ranges.getLuxuryMin()));
        snapshot.put("luxuryMax", plain(ranges.getLuxuryMax()));
        return snapshot;
    }

    // sem zeros à direita: 20 e 20.00 são o mesmo valor
    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }
}
