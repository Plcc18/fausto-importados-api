package com.example.fausto_importados_api;

import com.example.fausto_importados_api.dto.launch.LaunchDetail;
import com.example.fausto_importados_api.dto.launch.LaunchInput;
import com.example.fausto_importados_api.dto.priceranges.PriceRangesDetail;
import com.example.fausto_importados_api.dto.priceranges.PublicPriceRanges.Range;
import com.example.fausto_importados_api.dto.storecontact.StoreContactDetail;
import com.example.fausto_importados_api.dto.storecontact.StoreContactRequests;
import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.services.LaunchService;
import com.example.fausto_importados_api.services.PriceRangesService;
import com.example.fausto_importados_api.services.StoreContactService;
import com.example.fausto_importados_api.support.TestPostgres;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Novidades e faixas de preço sobre o schema do Flyway num PostgreSQL de verdade: as constraints conferem cada passo. */
@SpringBootTest
@ActiveProfiles("test")
class ProductLaunchPersistenceTest {

    @BeforeAll
    static void startDatabase() {
        TestPostgres.startOrSkip();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestPostgres.register(registry);
    }

    @Autowired LaunchService launches;
    @Autowired ProductRepository products;
    @Autowired PriceRangesService ranges;
    @Autowired StoreContactService contact;

    @Test
    void reordersShrinksGrowsAndDeletes() {
        UUID a = product();
        UUID b = product();
        UUID c = product();
        LaunchDetail launch = launches.create(new LaunchInput("Novidade", true, List.of(a, b, c), null));
        try {
            for (List<UUID> order : List.of(List.of(c, b, a), List.of(b), List.of(a, b), List.<UUID>of(), List.of(c, a))) {
                launch = launches.update(launch.id(), new LaunchInput("Novidade", true, order, launch.version()));
                assertThat(stored(launch.id())).isEqualTo(order);
            }
            assertThat(launches.published().launches()).extracting(l -> l.productIds()).contains(List.of(c, a));
        } finally {
            launches.delete(launch.id(), launch.version());
            products.deleteAllById(List.of(a, b, c));
        }
    }

    @Test
    void priceRangesStartWithTheStoreValues_andAcceptOpenEnds() {
        PriceRangesDetail seeded = ranges.detail();
        assertThat(seeded.gift().min()).isEqualByComparingTo("20");
        assertThat(seeded.gift().max()).isEqualByComparingTo("100");
        assertThat(seeded.luxury().min()).isEqualByComparingTo("200");
        assertThat(seeded.luxury().max()).isNull();

        PriceRangesDetail edited = ranges.update(new PriceRangesDetail(
                new Range(null, new BigDecimal("79.9")), new Range(new BigDecimal("350"), new BigDecimal("999.99")), seeded.version()));
        assertThat(ranges.published().gift().min()).isNull();
        assertThat(ranges.published().luxury().max()).isEqualByComparingTo("999.99");

        assertThat(ranges.update(new PriceRangesDetail(seeded.gift(), seeded.luxury(), edited.version())).luxury().max()).isNull();
    }

    @Test
    void theStoreWhatsappStartsWithTheOldNumber_andChangesAfterTheTest() {
        StoreContactDetail seeded = contact.detail();
        assertThat(seeded.whatsapp()).isEqualTo("5585996375030");
        assertThat(seeded.confirmedAt()).isNull();

        try {
            StoreContactDetail edited = change("8533334444", seeded.version());
            assertThat(edited.whatsapp()).isEqualTo("558533334444");
            assertThat(edited.confirmedAt()).isNotNull();
        } finally {
            assertThat(change(seeded.whatsapp(), contact.detail().version()).whatsapp()).isEqualTo(seeded.whatsapp());
        }
    }

    private StoreContactDetail change(String whatsapp, Long version) {
        StoreContactDetail started = contact.startTest(new StoreContactRequests.StartTest(whatsapp, version));
        return contact.confirm(new StoreContactRequests.Confirm(started.test().code(), started.version()));
    }

    private List<UUID> stored(UUID id) {
        return launches.list().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow().productIds();
    }

    private UUID product() {
        Product p = new Product();
        p.setName("Perfume " + UUID.randomUUID()); // nome, marca e tamanho não podem repetir
        p.setBrand("Marca");
        p.setDescription("d");
        p.setOlfactiveFamily("FLORAL");
        p.setCategory(Category.UNISSEX);
        p.setSize("100");
        p.setPrice(BigDecimal.TEN);
        p.setImage("/x.png");
        p.setInStock(true);
        p.setStockQuantity(5);
        return products.save(p).getId();
    }
}
