package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.model.Order;
import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.repository.OrderRepository;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T42: preço promocional da campanha. A loja ({@code /api/campaigns/active}) e o pedido usam a mesma conta, só com a
 * campanha no ar, e o preço cadastrado nunca muda.
 */
class CampaignDiscountsApiTest extends CampaignApiTestSupport {

    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;

    @BeforeEach
    void noOrders() {
        orders.deleteAll();
    }

    // ───────────────────────────── no ar e fora do ar ─────────────────────────────

    @Test
    void thePriceDropsOnlyWhileTheCampaignIsOnAir_inTheStoreAndInTheOrder() throws Exception {
        UUID id = product("199.90", null);
        String campaign = scheduled(collection("ofertas", percent(20), entry(id, null)));

        clock.set(days(1).minusMillis(1));
        assertThat(storePrices()).as("antes do início").isEmpty();
        assertThat(orderPrice(id)).isEqualByComparingTo("199.90");

        clock.set(days(1));
        assertThat(storePrices()).as("no início").containsExactly(Map.entry(id, new BigDecimal("159.92")));
        assertThat(orderPrice(id)).isEqualByComparingTo("159.92");

        clock.set(days(5).minusMillis(1));
        assertThat(orderPrice(id)).as("no último instante").isEqualByComparingTo("159.92");

        clock.set(days(5));
        assertThat(storePrices()).as("no fim").isEmpty();
        assertThat(orderPrice(id)).isEqualByComparingTo("199.90");

        Product stored = products.findById(id).orElseThrow();
        assertThat(stored.getPrice()).isEqualByComparingTo("199.90");
        assertThat(stored.getOriginalPrice()).isNull();
        assertThat(stored.getVersion()).isZero();
        assertThat(campaign).isNotBlank();
    }

    @Test
    void disablingTheCampaignRestoresThePriceAtOnce() throws Exception {
        UUID id = product("100.00", null);
        String campaign = onAir(collection("ofertas", percent(50), entry(id, null)));
        assertThat(storePrices()).containsEntry(id, new BigDecimal("50.0"));

        action(campaign, "disable");

        assertThat(storePrices()).isEmpty();
        assertThat(orderPrice(id)).isEqualByComparingTo("100.00");
    }

    @Test
    void onlyTheWinningCampaignDiscounts() throws Exception {
        UUID id = product("100.00", null);
        onAir(collection("ofertas", percent(50), entry(id, null)));
        Map<String, Object> stronger = complete("Mais forte");
        stronger.put("priority", 90);
        stronger.put("collections", List.of(collection("ofertas", percent(10), entry(id, null))));
        action(create(stronger).body().path("id").asText(), "activate-now");

        assertThat(storePrices()).containsExactly(Map.entry(id, new BigDecimal("90.0")));
        assertThat(orderPrice(id)).isEqualByComparingTo("90.00");
    }

    // ───────────────────────────── a conta ─────────────────────────────

    @Test
    void theProductDiscountReplacesTheCollectionOne_andDiscountsNeverAddUp() throws Exception {
        UUID own = product("100.00", null);
        UUID inherited = product("100.00", null);
        UUID both = product("100.00", null);
        UUID none = product("100.00", null);
        onAir(collection("ofertas", percent(30), entry(own, percent(10)), entry(inherited, null), entry(both, null)),
                collection("mais", fixed("45.50"), entry(both, null)),
                collection("vitrine", null, entry(both, null), entry(none, null)));

        Map<UUID, BigDecimal> prices = storePrices();

        assertThat(prices).containsOnlyKeys(own, inherited, both);
        assertThat(prices.get(own)).isEqualByComparingTo("90.00"); // o próprio, mesmo sendo menor
        assertThat(prices.get(inherited)).isEqualByComparingTo("70.00");
        assertThat(prices.get(both)).isEqualByComparingTo("54.50"); // o melhor dos dois, sem somar
        prices.forEach((id, price) -> {
            try {
                assertThat(orderPrice(id)).isEqualByComparingTo(price);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        assertThat(orderPrice(none)).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest(name = "{0} com {1} {2} = {3}")
    @CsvSource({
            "199.99, PERCENT, 15, 169.99", // 169,9915
            "0.05,   PERCENT, 50, 0.03",   // meio centavo sobe
            "249.90, FIXED, 49.95, 199.95",
            "10.00,  FIXED, 9.99, 0.01",
    })
    void pricesAreWholeCents(String price, String type, BigDecimal value, String expected) throws Exception {
        UUID id = product(price, null);
        onAir(collection("ofertas", null, entry(id, Map.of("type", type, "value", value))));

        assertThat(storePrices().get(id)).isEqualByComparingTo(expected);
        assertThat(orderPrice(id)).isEqualByComparingTo(expected);
    }

    @Test
    void theDiscountIsOverThePriceAndNotOverTheOriginalPrice() throws Exception {
        UUID id = product("100.00", "150.00");
        onAir(collection("ofertas", percent(10), entry(id, null)));

        assertThat(orderPrice(id)).isEqualByComparingTo("90.00");
    }

    @Test
    void aNewProductPriceReachesTheStoreAtOnce_andADiscountThatNoLongerFitsIsIgnored() throws Exception {
        UUID id = product("100.00", null);
        onAir(collection("ofertas", fixed("40.00"), entry(id, null)));
        assertThat(storePrices().get(id)).isEqualByComparingTo("60.00");

        patchPrice(id, "80.00");
        assertThat(storePrices().get(id)).isEqualByComparingTo("40.00");

        patchPrice(id, "40.00");
        assertThat(storePrices()).isEmpty();
        assertThat(orderPrice(id)).isEqualByComparingTo("40.00");
    }

    @Test
    void aDeactivatedProductHasNoPublicPrice() throws Exception {
        UUID id = product("100.00", null);
        onAir(collection("ofertas", percent(10), entry(id, null)));
        assertThat(call("DELETE", "/api/product/" + id, admin.token(), null, Map.of()).status()).isEqualTo(200);

        assertThat(storePrices()).isEmpty();
    }

    // ───────────────────────────── o pedido ─────────────────────────────

    @Test
    void theOrderIgnoresThePricesSentByTheCustomer() throws Exception {
        UUID id = product("100.00", null);
        onAir(collection("ofertas", percent(20), entry(id, null)));
        Map<String, Object> body = order(id, 3);
        body.put("total", 0.01);
        body.put("items", List.of(Map.of("productId", id, "quantity", 3, "unitPrice", 0.01, "onSale", false)));

        Res res = send(body);

        assertThat(res.status()).isEqualTo(200);
        assertThat(res.body().path("total").decimalValue()).isEqualByComparingTo("240.00");
        JsonNode item = res.body().path("items").path(0);
        assertThat(item.path("unitPrice").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(item.path("onSale").asBoolean()).isTrue();
        Order saved = orders.findAll().get(0);
        assertThat(saved.getTotal()).isEqualByComparingTo("240.00");
    }

    @Test
    void anOrderKeepsItsPriceAfterTheCampaignEnds() throws Exception {
        UUID id = product("100.00", null);
        String campaign = onAir(collection("ofertas", percent(20), entry(id, null)));
        String order = send(order(id, 1)).body().path("id").asText();
        action(campaign, "disable");

        Res done = call("POST", "/api/orders/" + order + "/complete", admin.token(), null,
                Map.of("Idempotency-Key", newKey()));

        assertThat(done.status()).isEqualTo(200);
        assertThat(done.body().path("total").decimalValue()).isEqualByComparingTo("80.00");
    }

    @Test
    void anOrderSeenWithAnotherTotalIsRefusedAndNotStored() throws Exception {
        UUID id = product("100.00", null);
        String campaign = onAir(collection("ofertas", percent(20), entry(id, null)));
        Map<String, Object> body = order(id, 2);
        body.put("expectedTotal", 160.0);
        assertThat(send(body).status()).isEqualTo(200);
        orders.deleteAll();
        action(campaign, "disable");

        Res stale = send(body);

        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("price_changed");
        assertThat(orders.count()).isZero();
        body.put("expectedTotal", 200);
        assertThat(send(body).status()).isEqualTo(200);
    }

    // ───────────────────────────── o painel ─────────────────────────────

    @Test
    void discountsAreReadBackEditedAndCopied() throws Exception {
        UUID a = product("100.00", null);
        UUID b = product("100.00", null);
        Res created = create(body(collection("ofertas", percent(20), entry(a, fixed("5.5")), entry(b, null))));
        assertThat(created.status()).isEqualTo(201);
        String id = created.body().path("id").asText();
        JsonNode offers = created.body().path("collections").path(0);
        assertDiscount(offers.path("discount"), "PERCENT", "20");
        assertDiscount(offers.path("products").path(0).path("discount"), "FIXED", "5.50");
        assertThat(offers.path("products").path(1).get("discount").isNull()).isTrue();

        // salvar de volta o que foi lido não muda nada
        Map<String, Object> same = edit(id, "Outro nome");
        clock.advance(Duration.ofMinutes(1)); // o histórico é lido pela hora
        assertThat(put(id, same).body().path("collections")).isEqualTo(created.body().path("collections"));
        assertThat(lastChanges(id).has("collections")).isFalse();

        Res copy = call("POST", BASE + "/" + id + "/duplicate", admin.token(), null, Map.of("Idempotency-Key", newKey()));
        JsonNode copied = copy.body().path("collections").path(0);
        assertDiscount(copied.path("discount"), "PERCENT", "20");
        assertDiscount(copied.path("products").path(0).path("discount"), "FIXED", "5.50");
    }

    @Test
    void theHistoryShowsWhatChangedInTheDiscounts() throws Exception {
        UUID a = product("100.00", null);
        UUID b = product("100.00", null);
        String id = create(body(collection("ofertas", percent(20), entry(a, fixed("5")), entry(b, null))))
                .body().path("id").asText();
        JsonNode added = lastChanges(id).path("collections").path("added").path(0);
        assertDiscount(added.path("discount"), "PERCENT", "20");
        assertThat(added.path("productDiscounts").path("count").asInt()).isEqualTo(1);

        Map<String, Object> change = edit(id, "Black Friday");
        Map<String, Object> offers = collection("ofertas", percent(30), entry(a, null), entry(b, percent(15)));
        offers.put("id", detail(id).path("collections").path(0).path("id").asText());
        change.put("collections", List.of(offers));
        clock.advance(Duration.ofMinutes(1));
        assertThat(put(id, change).status()).isEqualTo(200);

        JsonNode changed = lastChanges(id).path("collections").path("changed").path(0);
        assertDiscount(changed.path("changes").path("discount").path("from"), "PERCENT", "20");
        assertDiscount(changed.path("changes").path("discount").path("to"), "PERCENT", "30");
        JsonNode own = changed.path("productDiscounts");
        assertThat(own.path("count").asInt()).isEqualTo(2);
        assertThat(own.path("items").path(0).path("id").asText()).isEqualTo(a.toString());
        assertDiscount(own.path("items").path(0).path("from"), "FIXED", "5");
        assertThat(own.path("items").path(0).get("to").isNull()).isTrue();
        assertDiscount(own.path("items").path(1).path("to"), "PERCENT", "15");
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "PERCENT, 0", "PERCENT, 91", "PERCENT, 10.5", "PERCENT, -5",
            "FIXED, 0", "FIXED, -1", "FIXED, 1.999", "FIXED, 100", "FIXED, 150", "FIXED, 1e999",
    })
    void anInvalidDiscountIsRefusedOnTheProductAndOnTheCollection(String type, BigDecimal value) throws Exception {
        UUID id = product("100.00", null);
        Map<String, Object> discount = Map.of("type", type, "value", value);

        assertThat(create(body(collection("ofertas", null, entry(id, discount)))).fields())
                .containsExactly("collections[0].products[0].discount.value");
        assertThat(create(body(collection("ofertas", discount, entry(id, null)))).fields())
                .containsExactly("collections[0].discount.value");
        assertThat(campaigns.count()).isZero();
    }

    @Test
    void anIncompleteOrUnknownDiscountIsRefused() throws Exception {
        UUID id = product("100.00", null);

        assertThat(create(body(collection("ofertas", Map.of(), entry(id, null)))).fields())
                .containsExactlyInAnyOrder("collections[0].discount.type", "collections[0].discount.value");
        Res unknown = create(body(collection("ofertas", Map.of("type", "BRINDE", "value", 1), entry(id, null))));
        assertThat(unknown.status()).isEqualTo(400);
        assertThat(unknown.code()).isEqualTo("validation_failed");
        assertThat(unknown.fields()).containsExactly("collections[0].discount.type");
    }

    @Test
    void aCollectionDiscountInReaisOnlyNeedsToFitTheProductsThatUseIt() throws Exception {
        UUID cheap = product("30.00", null);
        UUID expensive = product("300.00", null);

        assertThat(create(body(collection("ofertas", fixed("50"), entry(cheap, percent(5)), entry(expensive, null))))
                .status()).isEqualTo(201);
        assertThat(create(body(collection("ofertas", fixed("50"), entry(cheap, null), entry(expensive, null))))
                .fields()).containsExactly("collections[0].discount.value");
    }

    // ───────────────────────────── helpers ─────────────────────────────

    private static void assertDiscount(JsonNode discount, String type, String value) {
        assertThat(discount.path("type").asText()).isEqualTo(type);
        assertThat(discount.path("value").decimalValue()).isEqualByComparingTo(value);
    }

    private Map<UUID, BigDecimal> storePrices() throws Exception {
        Map<UUID, BigDecimal> prices = new LinkedHashMap<>();
        call("GET", "/api/campaigns/active", null, null, Map.of()).body().path("campaign").path("prices")
                .forEach(p -> prices.put(UUID.fromString(p.path("productId").asText()), p.path("price").decimalValue()));
        return prices;
    }

    private BigDecimal orderPrice(UUID product) throws Exception {
        Res res = send(order(product, 1));
        assertThat(res.status()).as(res.body().toString()).isEqualTo(200);
        return res.body().path("items").path(0).path("unitPrice").decimalValue();
    }

    private Res send(Object body) throws Exception {
        return call("POST", "/api/orders", null, body, Map.of("Idempotency-Key", newKey()));
    }

    private static Map<String, Object> order(UUID product, int quantity) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerName", "Cliente");
        body.put("customerWhatsapp", "85999999999");
        body.put("paymentMethod", "pix");
        body.put("items", List.of(Map.of("productId", product, "quantity", quantity)));
        return body;
    }

    private void patchPrice(UUID product, String price) throws Exception {
        Long version = products.findById(product).orElseThrow().getVersion();
        assertThat(call("PATCH", "/api/product/" + product, admin.token(),
                Map.of("price", new BigDecimal(price), "version", version), Map.of()).status()).isEqualTo(200);
    }

    private JsonNode lastChanges(String id) throws Exception {
        String details = get(BASE + "/" + id + "/history").body().path("content").path(0).path("details").asText();
        return json.readTree(details).path("changes");
    }

    @SafeVarargs
    private String scheduled(Map<String, Object>... collections) throws Exception {
        Map<String, Object> body = body(collections);
        body.put("startsAt", days(1).toString());
        body.put("endsAt", days(5).toString());
        String id = create(body).body().path("id").asText();
        action(id, "publish");
        return id;
    }

    @SafeVarargs
    private String onAir(Map<String, Object>... collections) throws Exception {
        String id = create(body(collections)).body().path("id").asText();
        action(id, "activate-now");
        return id;
    }

    private void action(String id, String action) throws Exception {
        Res res = call("POST", BASE + "/" + id + "/" + action, admin.token(), Map.of("version", version(id)), Map.of());
        assertThat(res.status()).as(action + ": " + res.body()).isEqualTo(200);
    }

    @SafeVarargs
    private Map<String, Object> body(Map<String, Object>... collections) {
        Map<String, Object> body = complete("Black Friday");
        body.put("collections", List.of(collections));
        return body;
    }

    @SafeVarargs
    private static Map<String, Object> collection(String slug, Map<String, Object> discount, Map<String, Object>... entries) {
        Map<String, Object> collection = new LinkedHashMap<>();
        collection.put("title", "Coleção " + slug);
        collection.put("slug", slug);
        collection.put("discount", discount);
        collection.put("products", new ArrayList<>(Arrays.asList(entries)));
        return collection;
    }

    private static Map<String, Object> entry(UUID product, Map<String, Object> discount) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("productId", product);
        entry.put("discount", discount);
        return entry;
    }

    private static Map<String, Object> percent(int value) {
        return Map.of("type", "PERCENT", "value", value);
    }

    private static Map<String, Object> fixed(String value) {
        return Map.of("type", "FIXED", "value", new BigDecimal(value));
    }

    private UUID product(String price, String originalPrice) {
        Product p = new Product();
        p.setName("Perfume " + UUID.randomUUID());
        p.setBrand("Marca");
        p.setDescription("Descrição");
        p.setCategory(Category.UNISSEX);
        p.setOlfactiveFamily("FLORAL");
        p.setSize("100");
        p.setPrice(new BigDecimal(price));
        p.setOriginalPrice(originalPrice == null ? null : new BigDecimal(originalPrice));
        p.setImage("https://example.com/p.webp");
        p.setInStock(true);
        p.setStockQuantity(50);
        return products.save(p).getId();
    }
}
