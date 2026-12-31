package com.example.fausto_importados_api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.fausto_importados_api.repository.PriceRangesRepository;
import com.example.fausto_importados_api.services.PriceRangesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Faixas de "Presente" e "Luxo": edição no painel e o que a loja recebe. */
class PriceRangesApiTest extends CampaignApiTestSupport {

    private static final String ADMIN = "/api/admin/price-ranges";
    private static final String STORE = "/api/price-ranges";

    @Autowired PriceRangesRepository repository;
    @Autowired PriceRangesService service;

    @BeforeEach
    void defaults() {
        repository.deleteAll();
        service.invalidate();
    }

    @Test
    void theStoreStartsWithTheOldValues_andFollowsEachEditAtOnce() throws Exception {
        Res store = call("GET", STORE, null, null, Map.of());
        assertThat(store.status()).isEqualTo(200);
        assertThat(store.headers().get("Cache-Control")).isEqualTo("max-age=60, public");
        assertRange(store.body().path("gift"), "20", "100");
        assertRange(store.body().path("luxury"), "200", null);
        assertThat(store.body().has("version")).isFalse();

        Res first = put(range("30", "150.5"), range("300", null), null);
        assertThat(first.status()).as(String.valueOf(first.body())).isEqualTo(200);
        JsonNode after = call("GET", STORE, null, null, Map.of()).body();
        assertRange(after.path("gift"), "30", "150.5");
        assertRange(after.path("luxury"), "300", null);

        long version = get(ADMIN).body().path("version").asLong();
        assertThat(put(range("0", "50"), range(null, "900"), version).status()).isEqualTo(200);
        assertThat(put(range("1", "2"), range("3", "4"), version).status()).isEqualTo(409); // versão antiga
        assertRange(call("GET", STORE, null, null, Map.of()).body().path("luxury"), null, "900");
        assertThat(auditLog.findAll()).extracting(row -> row.getAction()).contains("PRICE_RANGES_UPDATED");
    }

    @ParameterizedTest
    @CsvSource({
            "50, 20, gift.max", "-1, 20, gift.min", "1.234, 20, gift.min", ", , gift.min", "1, 100000000, gift.max",
    })
    void refusesAnInvalidRange_andKeepsTheCurrentOne(String min, String max, String field) throws Exception {
        Res res = put(range(min, max), range("200", null), null);

        assertThat(res.status()).isEqualTo(400);
        assertThat(res.body().path("fields").get(0).path("field").asText()).isEqualTo(field);
        assertRange(call("GET", STORE, null, null, Map.of()).body().path("gift"), "20", "100");
    }

    @Test
    void onlyAdministratorsReachThePanelRoutes() throws Exception {
        assertThat(call("GET", ADMIN, null, null, Map.of()).status()).isEqualTo(401);
        assertThat(call("PUT", ADMIN, null, Map.of(), Map.of()).status()).isEqualTo(401);
        assertThat(call("PUT", STORE, null, Map.of(), Map.of()).status()).isEqualTo(401);
    }

    private Res put(Map<String, Object> gift, Map<String, Object> luxury, Long version) throws Exception {
        Map<String, Object> input = new HashMap<>(Map.of("gift", gift, "luxury", luxury));
        input.put("version", version);
        return call("PUT", ADMIN, admin.token(), input, Map.of());
    }

    private static Map<String, Object> range(String min, String max) {
        Map<String, Object> range = new HashMap<>();
        range.put("min", min == null ? null : new java.math.BigDecimal(min));
        range.put("max", max == null ? null : new java.math.BigDecimal(max));
        return range;
    }

    private static void assertRange(JsonNode range, String min, String max) {
        assertBound(range.path("min"), min);
        assertBound(range.path("max"), max);
    }

    private static void assertBound(JsonNode node, String expected) {
        if (expected == null) {
            assertThat(node.isNull()).isTrue();
        } else {
            assertThat(node.decimalValue()).isEqualByComparingTo(expected);
        }
    }
}
