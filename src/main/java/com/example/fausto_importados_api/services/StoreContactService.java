package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.audit.AuditAction;
import com.example.fausto_importados_api.audit.AuditService;
import com.example.fausto_importados_api.concurrency.ApiProblemException;
import com.example.fausto_importados_api.concurrency.Transactions;
import com.example.fausto_importados_api.concurrency.Versions;
import com.example.fausto_importados_api.dto.storecontact.PublicStoreContact;
import com.example.fausto_importados_api.dto.storecontact.StoreContactDetail;
import com.example.fausto_importados_api.dto.storecontact.StoreContactRequests;
import com.example.fausto_importados_api.dto.validation.FieldChecks;
import com.example.fausto_importados_api.model.StoreContact;
import com.example.fausto_importados_api.repository.StoreContactRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * WhatsApp da loja. Um número novo só passa a valer depois do teste: o painel manda um código para ele pelo WhatsApp e
 * o administrador digita o que chegou. Testar o número atual só renova a data da confirmação.
 */
@Service
public class StoreContactService {

    /** Quanto a resposta pública fica em memória; também é o {@code max-age} dela. */
    public static final Duration TTL = Duration.ofSeconds(60);

    static final Duration TEST_TTL = Duration.ofMinutes(30);

    /** O número que a loja usava antes desta configuração (o mesmo da V15). */
    static final String DEFAULT_WHATSAPP = "5585996375030";

    private static final String COUNTRY = "55";
    /** DDD e celular (9 + 8 dígitos) ou fixo (o WhatsApp Business aceita). */
    private static final Pattern NATIONAL = Pattern.compile("[1-9][1-9](?:9\\d{8}|[2-5]\\d{7})");

    private record Entry(PublicStoreContact contact, Instant loadedAt) {

        // "antes de carregada" = o relógio voltou: não dá para confiar na validade
        boolean isFresh(Instant now) {
            return !now.isBefore(loadedAt) && now.isBefore(loadedAt.plus(TTL));
        }
    }

    private final SecureRandom random = new SecureRandom();
    private final StoreContactRepository repository;
    private final Transactions transactions;
    private final Versions versions;
    private final AuditService audit;
    private final Clock clock;

    private volatile Entry entry;

    public StoreContactService(
            StoreContactRepository repository,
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

    public PublicStoreContact published() {
        Entry current = entry;
        if (current != null && current.isFresh(clock.instant())) {
            return current.contact();
        }
        synchronized (this) { // uma consulta só, mesmo com muitas visitas chegando juntas
            Instant now = clock.instant();
            if (entry == null || !entry.isFresh(now)) {
                entry = new Entry(new PublicStoreContact(detail().whatsapp()), now);
            }
            return entry.contact();
        }
    }

    /** Chamar depois do commit. Sincronizado com a carga, que não pode guardar o que leu antes da alteração. */
    public synchronized void invalidate() {
        entry = null;
    }

    // ───────────────────────────── painel ─────────────────────────────

    public StoreContactDetail detail() {
        return toDetail(repository.findById(StoreContact.ID).orElseGet(StoreContactService::defaults));
    }

    public StoreContactDetail startTest(StoreContactRequests.StartTest input) {
        String number = normalize(input.whatsapp());
        String code = "%06d".formatted(random.nextInt(1_000_000));
        return transactions.run(() -> {
            StoreContact contact = locked(input.version());
            contact.setPendingWhatsapp(number);
            contact.setPendingCode(code);
            contact.setPendingExpiresAt(now().plus(TEST_TTL));
            StoreContact saved = save(contact);
            transactions.afterCommit(() -> audit.recordSuccess(AuditAction.STORE_WHATSAPP_TEST_STARTED,
                    "STORE_CONTACT", saved.getId(), Map.of("whatsapp", number)));
            return toDetail(saved);
        });
    }

    public StoreContactDetail confirm(StoreContactRequests.Confirm input) {
        return transactions.run(() -> {
            StoreContact contact = locked(input.version());
            if (!hasOpenTest(contact)) {
                throw new ApiProblemException(HttpStatus.CONFLICT, "whatsapp_test_expired",
                        "O teste venceu. Comece de novo.");
            }
            FieldChecks checks = new FieldChecks();
            if (input.code() == null || !contact.getPendingCode().equals(input.code().strip())) {
                checks.reject("code", "Código incorreto. Confira a mensagem que chegou no número testado.");
            }
            checks.throwIfInvalid();

            String before = contact.getWhatsapp();
            String after = contact.getPendingWhatsapp();
            contact.setWhatsapp(after);
            contact.setWhatsappConfirmedAt(now());
            contact.setPendingWhatsapp(null);
            contact.setPendingCode(null);
            contact.setPendingExpiresAt(null);
            StoreContact saved = save(contact);
            transactions.afterCommit(() -> {
                invalidate();
                audit.recordSuccess(AuditAction.STORE_WHATSAPP_CONFIRMED, "STORE_CONTACT", saved.getId(),
                        Map.of("before", before, "after", after));
            });
            return toDetail(saved);
        });
    }

    private StoreContact locked(Long version) {
        StoreContact contact = repository.findByIdForUpdate(StoreContact.ID).orElseGet(StoreContactService::defaults);
        if (contact.getVersion() != null) { // nulo = ainda não há linha gravada para comparar
            versions.check(version, contact.getVersion());
        }
        return contact;
    }

    private StoreContact save(StoreContact contact) {
        contact.setUpdatedAt(now());
        return repository.saveAndFlush(contact);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private boolean hasOpenTest(StoreContact contact) {
        return contact.getPendingExpiresAt() != null && clock.instant().isBefore(contact.getPendingExpiresAt());
    }

    /** Aceita com ou sem máscara e DDI; devolve DDI + DDD + número. */
    private static String normalize(String value) {
        String digits = value == null ? "" : value.replaceAll("\\D", "");
        // pelo tamanho: 55 também é um DDD
        String national = digits.length() > 11 && digits.startsWith(COUNTRY) ? digits.substring(2) : digits;
        if (!NATIONAL.matcher(national).matches()) {
            FieldChecks checks = new FieldChecks();
            checks.reject("whatsapp", "Informe um número do Brasil com DDD, como (85) 99999-9999.");
            checks.throwIfInvalid();
        }
        return COUNTRY + national;
    }

    private static StoreContact defaults() {
        StoreContact contact = new StoreContact();
        contact.setWhatsapp(DEFAULT_WHATSAPP);
        return contact;
    }

    private StoreContactDetail toDetail(StoreContact contact) {
        StoreContactDetail.Test test = hasOpenTest(contact)
                ? new StoreContactDetail.Test(
                        contact.getPendingWhatsapp(), contact.getPendingCode(), contact.getPendingExpiresAt())
                : null;
        return new StoreContactDetail(
                contact.getWhatsapp(), contact.getWhatsappConfirmedAt(), test, contact.getVersion());
    }
}
