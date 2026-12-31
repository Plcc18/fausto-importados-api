package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.model.Order;
import com.example.fausto_importados_api.model.OrderItem;
import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.model.enums.OrderStatus;
import com.example.fausto_importados_api.repository.OrderRepository;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.services.BestSellers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code GET /api/product/best-sellers}: o que conta como venda, a ordem e o que a rota pública revela. */
class BestSellersApiTest extends CampaignApiTestSupport {

    private static final String URL = "/api/product/best-sellers";

    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void noOrders() {
        orders.deleteAll();
        clock.advance(BestSellers.TTL); // a classificação do teste anterior já não vale
        clock.advance(Duration.ofDays(counter++));
    }

    private static int counter = 1;

    @Test
    void ranksByUnitsSoldAcrossOrders() throws Exception {
        UUID one = product(true);
        UUID two = product(true);
        UUID three = product(true);
        order(OrderStatus.COMPLETED, 1, one, 3);
        order(OrderStatus.COMPLETED, 2, two, 2);
        order(OrderStatus.COMPLETED, 3, two, 2);
        order(OrderStatus.COMPLETED, 4, three, 1);

        assertThat(ranking()).containsExactly(two.toString(), one.toString(), three.toString());
    }

    @Test
    void ignoresPendingCancelledOldAndInactive() throws Exception {
        UUID sold = product(true);
        order(OrderStatus.COMPLETED, 89, sold, 1);
        order(OrderStatus.PENDING, 1, product(true), 9);
        order(OrderStatus.CANCELLED, 1, product(true), 9);
        order(OrderStatus.COMPLETED, 91, product(true), 9);
        order(OrderStatus.COMPLETED, 1, product(false), 9);
        order(OrderStatus.COMPLETED, 1, UUID.randomUUID(), 9); // produto excluído

        assertThat(ranking()).containsExactly(sold.toString());
    }

    @Test
    void salesResetInThePanelStillCount() throws Exception {
        UUID sold = product(true);
        order(OrderStatus.COMPLETED, 1, sold, 1);
        jdbc.update("update orders set hidden_from_panel = true, hidden_from_report = true, hidden_from_notifications = true");

        assertThat(ranking()).containsExactly(sold.toString());
    }

    @Test
    void isPublicCacheableAndRevealsNoQuantities() throws Exception {
        order(OrderStatus.COMPLETED, 1, product(true), 7);

        Res res = call("GET", URL, null, null, Map.of());

        assertThat(res.status()).isEqualTo(200);
        assertThat(res.headers().get("Cache-Control")).isEqualTo("max-age=600, public");
        assertThat(res.body().properties()).extracting(Map.Entry::getKey).containsExactly("productIds");
        assertThat(res.body().path("productIds").get(0).isTextual()).isTrue();
    }

    private List<String> ranking() throws Exception {
        List<String> ids = new ArrayList<>();
        call("GET", URL, null, null, Map.of()).body().path("productIds").forEach(id -> ids.add(id.asText()));
        return ids;
    }

    private void order(OrderStatus status, int daysAgo, UUID productId, int quantity) {
        Order order = new Order();
        order.setCustomerName("Cliente");
        order.setCustomerWhatsapp("85999999999");
        order.setPaymentMethod("PIX");
        order.setTotal(BigDecimal.TEN);
        order.setStatus(status);
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProductId(productId);
        item.setProductName("Perfume");
        item.setProductSize("100");
        item.setQuantity(quantity);
        item.setUnitPrice(BigDecimal.TEN);
        order.getItems().add(item);
        UUID id = orders.saveAndFlush(order).getId();
        jdbc.update("update orders set created_at = ? where id = ?",
                LocalDateTime.ofInstant(clock.instant().minus(Duration.ofDays(daysAgo)), ZoneId.systemDefault()), id);
    }

    private UUID product(boolean active) {
        Product p = new Product();
        p.setName("Perfume");
        p.setBrand("Marca");
        p.setDescription("d");
        p.setOlfactiveFamily("FLORAL");
        p.setCategory(Category.UNISSEX);
        p.setSize("100");
        p.setPrice(BigDecimal.TEN);
        p.setImage("/x.png");
        p.setInStock(true);
        p.setStockQuantity(5);
        p.setActive(active);
        return products.save(p).getId();
    }
}
