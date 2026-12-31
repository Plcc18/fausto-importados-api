package com.example.fausto_importados_api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.fausto_importados_api.dto.auth.ProductRequestDTO;
import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.services.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Marcação "Body Splash" do produto. */
class BodySplashApiTest extends CampaignApiTestSupport {

    @Autowired ProductRepository products;
    @Autowired ProductService service;

    @Test
    void isCreatedReturnedToTheStoreAndPatched() throws Exception {
        String name = "Splash " + UUID.randomUUID();
        Map<String, Object> input = new HashMap<>(Map.of(
                "name", name, "brand", "Marca", "description", "d", "olfactiveFamily", "FLORAL", "category", "FEMININO",
                "size", "200", "price", 50, "image", "/x.png", "inStock", true, "stockQuantity", 3));
        input.put("bodySplash", true);
        Res created = call("POST", "/api/product", admin.token(), input, Map.of("Idempotency-Key", newKey()));
        assertThat(created.status()).as(String.valueOf(created.body())).isEqualTo(201);

        Product product = products.findAll().stream().filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
        JsonNode store = call("GET", "/api/product/" + product.getId(), null, null, Map.of()).body();
        assertThat(store.path("bodySplash").asBoolean()).isTrue();
        assertThat(store.path("category").asText()).isEqualTo("FEMININO");

        Res patched = call("PATCH", "/api/product/" + product.getId(), admin.token(),
                Map.of("bodySplash", false, "version", product.getVersion()), Map.of());
        assertThat(patched.body().path("bodySplash").asBoolean()).isFalse();
    }

    @Test
    void anEditWithoutTheField_fromTheOldPanel_keepsTheMark() {
        Product product = service.save(product(true));

        assertThat(replace(product, null).getBodySplash()).isTrue();
        assertThat(replace(product, false).getBodySplash()).isFalse();
        assertThat(service.save(product(null)).getBodySplash()).isFalse();
    }

    private Product replace(Product p, Boolean bodySplash) {
        Long version = products.findById(p.getId()).orElseThrow().getVersion();
        return service.replace(p.getId(), new ProductRequestDTO(p.getName(), p.getBrand(), "outra", "FLORAL",
                Category.FEMININO, p.getSize(), BigDecimal.TEN, null, "/x.png", false, bodySplash, true, 3, version),
                null).product();
    }

    private static Product product(Boolean bodySplash) {
        Product p = new Product();
        p.setName("Splash " + UUID.randomUUID());
        p.setBrand("Marca");
        p.setDescription("d");
        p.setOlfactiveFamily("FLORAL");
        p.setCategory(Category.FEMININO);
        p.setSize("200");
        p.setPrice(BigDecimal.TEN);
        p.setImage("/x.png");
        p.setInStock(true);
        p.setStockQuantity(3);
        if (bodySplash != null) {
            p.setBodySplash(bodySplash);
        }
        return p;
    }
}
