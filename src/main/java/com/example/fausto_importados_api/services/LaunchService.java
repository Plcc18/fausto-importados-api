package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.audit.AuditAction;
import com.example.fausto_importados_api.audit.AuditDiff;
import com.example.fausto_importados_api.audit.AuditService;
import com.example.fausto_importados_api.concurrency.Transactions;
import com.example.fausto_importados_api.concurrency.Versions;
import com.example.fausto_importados_api.dto.launch.LaunchDetail;
import com.example.fausto_importados_api.dto.launch.LaunchInput;
import com.example.fausto_importados_api.dto.launch.PublicLaunches;
import com.example.fausto_importados_api.dto.validation.FieldChecks;
import com.example.fausto_importados_api.model.ProductLaunch;
import com.example.fausto_importados_api.repository.ProductLaunchRepository;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.repository.ProductRepository.ProductPrice;
import com.example.fausto_importados_api.services.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Novidades da loja: seções com nome próprio e produtos escolhidos no painel. Nunca mexe nos produtos. */
@Service
public class LaunchService {

    /** Quanto a resposta pública fica em memória; também é o {@code max-age} dela. */
    public static final Duration TTL = Duration.ofSeconds(60);

    static final int MAX_LAUNCHES = 8;
    static final int MAX_PRODUCTS = 60;
    private static final int MAX_TITLE = 60;

    private record Entry(PublicLaunches launches, Instant loadedAt) {

        // "antes de carregada" = o relógio voltou: não dá para confiar na validade
        boolean isFresh(Instant now) {
            return !now.isBefore(loadedAt) && now.isBefore(loadedAt.plus(TTL));
        }
    }

    private final ProductLaunchRepository launches;
    private final ProductRepository products;
    private final Transactions transactions;
    private final Versions versions;
    private final AuditService audit;
    private final Clock clock;

    private volatile Entry entry;

    public LaunchService(
            ProductLaunchRepository launches,
            ProductRepository products,
            Transactions transactions,
            Versions versions,
            AuditService audit,
            Clock clock
    ) {
        this.launches = launches;
        this.products = products;
        this.transactions = transactions;
        this.versions = versions;
        this.audit = audit;
        this.clock = clock;
    }

    // ───────────────────────────── loja ─────────────────────────────

    /** Só as ligadas e com algum produto ativo. */
    public PublicLaunches published() {
        Entry current = entry;
        if (current != null && current.isFresh(clock.instant())) {
            return current.launches();
        }
        synchronized (this) { // uma consulta só, mesmo com muitas visitas chegando juntas
            Instant now = clock.instant();
            if (entry == null || !entry.isFresh(now)) {
                entry = new Entry(load(), now);
            }
            return entry.launches();
        }
    }

    /** Chamar depois do commit. Sincronizado com a carga, que não pode guardar o que leu antes da alteração. */
    public synchronized void invalidate() {
        entry = null;
    }

    private PublicLaunches load() {
        List<ProductLaunch> active = launches.findAllNewestFirst().stream().filter(ProductLaunch::isActive).toList();
        List<UUID> ids = active.stream().flatMap(launch -> launch.getProductIds().stream()).distinct().toList();
        Set<UUID> available = ids.isEmpty() ? Set.of()
                : products.findActivePrices(ids).stream().map(ProductPrice::id).collect(Collectors.toSet());
        return new PublicLaunches(active.stream()
                .map(launch -> new PublicLaunches.Launch(launch.getId(), launch.getTitle(),
                        launch.getProductIds().stream().filter(available::contains).toList()))
                .filter(launch -> !launch.productIds().isEmpty())
                .toList());
    }

    // ───────────────────────────── painel ─────────────────────────────

    public List<LaunchDetail> list() {
        return launches.findAllNewestFirst().stream().map(LaunchDetail::from).toList();
    }

    public LaunchDetail create(LaunchInput input) {
        return transactions.run(() -> {
            LaunchInput clean = validate(input);
            if (launches.count() >= MAX_LAUNCHES) {
                FieldChecks full = new FieldChecks();
                full.reject("title", "A loja leva até " + MAX_LAUNCHES + " novidades. Exclua uma antiga antes de criar outra.");
                full.throwIfInvalid();
            }
            ProductLaunch launch = new ProductLaunch();
            launch.setCreatedAt(now());
            apply(clean, launch);
            ProductLaunch saved = launches.saveAndFlush(launch);
            record(AuditAction.LAUNCH_CREATED, saved.getId(), Map.of(), snapshot(saved));
            return LaunchDetail.from(saved);
        });
    }

    public LaunchDetail update(UUID id, LaunchInput input) {
        return transactions.run(() -> {
            ProductLaunch launch = lock(id, input.version());
            LaunchInput clean = validate(input);
            Map<String, Object> before = snapshot(launch);
            apply(clean, launch);
            launches.flush();
            record(AuditAction.LAUNCH_UPDATED, id, before, snapshot(launch));
            return LaunchDetail.from(launch);
        });
    }

    public void delete(UUID id, Long version) {
        transactions.execute(() -> {
            ProductLaunch launch = lock(id, version);
            record(AuditAction.LAUNCH_DELETED, id, snapshot(launch), Map.of());
            launches.delete(launch);
            launches.flush();
        });
    }

    private ProductLaunch lock(UUID id, Long version) {
        ProductLaunch launch = launches.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Novidade não encontrada."));
        versions.check(version, launch.getVersion());
        return launch;
    }

    private void apply(LaunchInput clean, ProductLaunch launch) {
        launch.setTitle(clean.title());
        launch.setActive(clean.active());
        if (!launch.getProductIds().equals(clean.productIds())) {
            launch.getProductIds().clear();
            launch.getProductIds().addAll(clean.productIds());
        }
        launch.setUpdatedAt(now());
    }

    private LaunchInput validate(LaunchInput input) {
        FieldChecks checks = new FieldChecks();
        String title = checks.requiredText("title", input.title(), MAX_TITLE);
        if (input.active() == null) {
            checks.reject("active", "Informe se a novidade aparece na loja.");
        }
        List<UUID> ids = input.productIds() == null ? List.of() : input.productIds();
        if (ids.size() > MAX_PRODUCTS) {
            checks.reject("productIds", "Use no máximo " + MAX_PRODUCTS + " produtos.");
        } else if (ids.stream().anyMatch(Objects::isNull)) {
            checks.reject("productIds", "Há um produto sem identificação.");
        } else if (new HashSet<>(ids).size() != ids.size()) {
            checks.reject("productIds", "Há um produto repetido.");
        } else if (!ids.isEmpty()) {
            Set<UUID> found = products.findPrices(ids).stream()
                    .map(ProductPrice::id).collect(Collectors.toSet());
            if (!found.containsAll(ids)) {
                checks.reject("productIds", "Um dos produtos não existe mais. Recarregue a página.");
            }
        }
        checks.throwIfInvalid();
        return new LaunchInput(title, input.active(), ids, input.version());
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static Map<String, Object> snapshot(ProductLaunch launch) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("title", launch.getTitle());
        snapshot.put("active", launch.isActive());
        snapshot.put("productIds", launch.getProductIds().stream().map(UUID::toString).toList());
        return snapshot;
    }

    private void record(AuditAction action, UUID id, Map<String, Object> before, Map<String, Object> after) {
        Map<String, Object> changes = AuditDiff.diff(before, after);
        transactions.afterCommit(() -> {
            invalidate();
            audit.recordSuccess(action, "LAUNCH", id, Map.of("changes", changes));
        });
    }
}
