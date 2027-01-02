package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.model.enums.Role;
import com.example.fausto_importados_api.repository.StoreContactRepository;
import com.example.fausto_importados_api.services.StoreContactService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** WhatsApp da loja: o número só muda depois do teste, e a loja acompanha. */
class StoreContactApiTest extends CampaignApiTestSupport {

    private static final String ADMIN = "/api/admin/store-contact";
    private static final String STORE = "/api/store-contact";
    private static final String CURRENT = "5585996375030";
    private static final String NEW = "5585988887777";

    @Autowired StoreContactRepository repository;
    @Autowired StoreContactService service;

    @BeforeEach
    void defaults() {
        repository.deleteAll();
        service.invalidate();
    }

    @Test
    void theNumberOnlyChangesAfterTheRightCode() throws Exception {
        Res store = call("GET", STORE, null, null, Map.of());
        assertThat(store.status()).isEqualTo(200);
        assertThat(store.headers().get("Cache-Control")).isEqualTo("max-age=60, public");
        assertThat(get(ADMIN).body().path("confirmedAt").isNull()).isTrue();

        JsonNode started = start("(85) 98888-7777", null).body();
        String code = started.path("test").path("code").asText();
        assertThat(code).matches("\\d{6}");
        assertThat(started.path("test").path("whatsapp").asText()).isEqualTo(NEW);
        assertThat(started.path("whatsapp").asText()).isEqualTo(CURRENT);
        assertThat(storeBody().path("whatsapp").asText()).isEqualTo(CURRENT);
        assertThat(storeBody().size()).as("a loja não recebe o teste").isEqualTo(1);

        long version = started.path("version").asLong();
        Res wrong = confirm(code.equals("000000") ? "000001" : "000000", version);
        assertThat(wrong.status()).isEqualTo(400);
        assertThat(wrong.fields()).containsExactly("code");
        assertThat(storeBody().path("whatsapp").asText()).isEqualTo(CURRENT);

        Res right = confirm(" " + code + " ", version);
        assertThat(right.status()).as(String.valueOf(right.body())).isEqualTo(200);
        assertThat(right.body().path("whatsapp").asText()).isEqualTo(NEW);
        assertThat(right.body().path("confirmedAt").asText()).isEqualTo(NOW.toString());
        assertThat(right.body().path("test").isNull()).isTrue();
        assertThat(storeBody().path("whatsapp").asText()).isEqualTo(NEW);

        assertThat(confirm(code, version).code()).as("repetida").isEqualTo("version_conflict");
        assertThat(auditLog.findAll()).extracting(row -> row.getAction())
                .contains("STORE_WHATSAPP_TEST_STARTED", "STORE_WHATSAPP_CONFIRMED");
    }

    @Test
    void aNewTestReplacesTheOther_andAnExpiredOneIsRefused() throws Exception {
        JsonNode first = start(NEW, null).body();
        JsonNode second = start("85977776666", first.path("version").asLong()).body();
        assertThat(confirm(first.path("test").path("code").asText(), first.path("version").asLong()).status())
                .isEqualTo(409);

        clock.set(NOW.plus(Duration.ofMinutes(30)));
        admin = signIn(Role.ADMIN); // o token anterior também venceu
        assertThat(get(ADMIN).body().path("test").isNull()).isTrue();
        assertThat(confirm(second.path("test").path("code").asText(), second.path("version").asLong()).code())
                .isEqualTo("whatsapp_test_expired");
        assertThat(storeBody().path("whatsapp").asText()).isEqualTo(CURRENT);
    }

    @ParameterizedTest
    @CsvSource({
            "+55 (85) 98888-7777, 5585988887777", "8533334444, 558533334444", "55988887777, 5555988887777",
    })
    void acceptsMaskCountryCodeAndLandline(String typed, String stored) throws Exception {
        assertThat(start(typed, null).body().path("test").path("whatsapp").asText()).isEqualTo(stored);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "988887777", "85888877776", "05988887777", "8563334444", "+1 212 555 0100 99", "abc"})
    void refusesAnInvalidNumber(String typed) throws Exception {
        Res res = start(typed, null);
        assertThat(res.status()).isEqualTo(400);
        assertThat(res.fields()).containsExactly("whatsapp");
    }

    @Test
    void changingAsksForTheSecondFactor_andOnlyAdministratorsGetIn() throws Exception {
        assertThat(call("GET", ADMIN, null, null, Map.of()).status()).isEqualTo(401);
        assertThat(call("PUT", ADMIN, null, Map.of(), Map.of()).status()).isEqualTo(401);
        assertThat(call("PUT", STORE, null, Map.of(), Map.of()).status()).isEqualTo(401);

        String proof = requireSecondFactor();
        assertThat(start(NEW, null).code()).isEqualTo("reauth_required");
        assertThat(confirm("123456", null).code()).isEqualTo("reauth_required");
        assertThat(call("PUT", ADMIN + "/test", admin.token(), Map.of("whatsapp", NEW), Map.of("X-Reauth", proof))
                .status()).isEqualTo(200);
    }

    private JsonNode storeBody() throws Exception {
        return call("GET", STORE, null, null, Map.of()).body();
    }

    private Res start(String whatsapp, Long version) throws Exception {
        return send(ADMIN + "/test", "whatsapp", whatsapp, version);
    }

    private Res confirm(String code, Long version) throws Exception {
        return send(ADMIN, "code", code, version);
    }

    private Res send(String url, String field, String value, Long version) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of(field, value));
        body.put("version", version);
        return call("PUT", url, admin.token(), body, Map.of());
    }
}
