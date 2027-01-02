package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.repository.OrderRepository;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Pedido conferido com o estoque na criação, e o que a loja fica sabendo dele. */
class OrderStockApiTest extends CampaignApiTestSupport {

    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;

    @BeforeEach
    void noOrders() {
        orders.deleteAll();
    }

    @Test
    void anOrderAboveTheStockIsRefusedWithWhatIsLeft_andNotStored() throws Exception {
        UUID one = product(1);
        UUID many = product(50);

        Res refused = send(item(one, 2), item(many, 3));

        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.code()).isEqualTo("insufficient_stock");
        assertThat(refused.body().path("items")).hasSize(1);
        JsonNode shortage = refused.body().path("items").path(0);
        assertThat(shortage.path("productId").asText()).isEqualTo(one.toString());
        assertThat(shortage.path("available").asInt()).isEqualTo(1);
        assertThat(orders.count()).isZero();

        assertThat(send(item(one, 1), item(many, 3)).status()).isEqualTo(200);
    }

    @Test
    void theSameProductInTwoItemsCountsTogether() throws Exception {
        UUID id = product(2);

        assertThat(send(item(id, 1), item(id, 2)).code()).isEqualTo("insufficient_stock");
        assertThat(send(item(id, 1), item(id, 1)).status()).isEqualTo(200);
    }

    @Test
    void aSoldOutProductIsRefused() throws Exception {
        Res refused = send(item(product(0), 1));

        assertThat(refused.code()).isEqualTo("insufficient_stock");
        assertThat(refused.body().path("items").path(0).path("available").asInt(-1)).isZero();
    }

    @Test
    void anOrderDoesNotReserve_andOnlyTheFirstCompletedTakesTheLastUnit() throws Exception {
        UUID id = product(1);
        String first = send(item(id, 1)).body().path("id").asText();
        String second = send(item(id, 1)).body().path("id").asText();

        assertThat(completeOrder(first).status()).isEqualTo(200);
        assertThat(completeOrder(second).status()).isEqualTo(409);
        assertThat(products.findById(id).orElseThrow().getStockQuantity()).isZero();
        assertThat(send(item(id, 1)).code()).isEqualTo("insufficient_stock");
    }

    @Test
    void theStoreLearnsTheQuantityOnlyWhenItIsLow() throws Exception {
        UUID low = product(5);
        UUID high = product(6);
        UUID none = product(0);

        assertThat(inCatalog(low).path("availableQuantity").asInt(-1)).isEqualTo(5);
        assertThat(inCatalog(none).path("availableQuantity").asInt(-1)).isZero();
        assertThat(inCatalog(high).has("availableQuantity")).isFalse();
        assertThat(inCatalog(low).has("stockQuantity")).isFalse();
    }

    @Test
    void aFractionalQuantityIsRefused_insteadOfCut() throws Exception {
        UUID id = product(5);

        assertThat(send(Map.of("productId", id, "quantity", 1.5)).status()).isEqualTo(400);
        assertThat(orders.count()).isZero();

        assertThat(patchStock(id, 2.5).status()).isEqualTo(400);
        assertThat(products.findById(id).orElseThrow().getStockQuantity()).isEqualTo(5);
        assertThat(patchStock(id, 2).status()).isEqualTo(200);
        assertThat(products.findById(id).orElseThrow().getStockQuantity()).isEqualTo(2);
    }

    private Res patchStock(UUID id, Number quantity) throws Exception {
        long version = products.findById(id).orElseThrow().getVersion();
        return call("PATCH", "/api/product/" + id, admin.token(),
                Map.of("stockQuantity", quantity, "version", version), Map.of());
    }

    private JsonNode inCatalog(UUID id) throws Exception {
        for (JsonNode p : call("GET", "/api/product", null, null, Map.of()).body().path("content")) {
            if (p.path("id").asText().equals(id.toString())) return p;
        }
        throw new AssertionError("fora do catálogo: " + id);
    }

    private Res completeOrder(String order) throws Exception {
        return call("POST", "/api/orders/" + order + "/complete", admin.token(), null, Map.of("Idempotency-Key", newKey()));
    }

    @SafeVarargs
    private Res send(Map<String, Object>... items) throws Exception {
        return call("POST", "/api/orders", null, Map.of("customerName", "Cliente", "customerWhatsapp", "85999999999",
                "paymentMethod", "pix", "items", Arrays.asList(items)), Map.of("Idempotency-Key", newKey()));
    }

    private static Map<String, Object> item(UUID product, int quantity) {
        return Map.of("productId", product, "quantity", quantity);
    }

    private UUID product(int stock) {
        Product p = new Product();
        p.setName("Perfume " + UUID.randomUUID());
        p.setBrand("Marca");
        p.setDescription("Descrição");
        p.setCategory(Category.UNISSEX);
        p.setOlfactiveFamily("FLORAL");
        p.setSize("100");
        p.setPrice(new BigDecimal("100.00"));
        p.setImage("https://example.com/p.webp");
        p.setInStock(stock > 0);
        p.setStockQuantity(stock);
        return products.save(p).getId();
    }
}
