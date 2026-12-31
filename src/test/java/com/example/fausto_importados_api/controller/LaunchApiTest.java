package com.example.fausto_importados_api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.model.enums.Role;
import com.example.fausto_importados_api.repository.ProductLaunchRepository;
import com.example.fausto_importados_api.repository.ProductRepository;
import com.example.fausto_importados_api.services.LaunchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Novidades: gestão no painel ({@code /api/admin/launches}) e o que a loja recebe ({@code /api/launches}). */
class LaunchApiTest extends CampaignApiTestSupport {

    private static final String ADMIN = "/api/admin/launches";
    private static final String STORE = "/api/launches";
    private static final String TITLE = "Coleção Body Splash";

    @Autowired ProductRepository products;
    @Autowired ProductLaunchRepository launches;
    @Autowired LaunchService service;

    @BeforeEach
    void noLaunches() {
        launches.deleteAll();
        service.invalidate();
    }

    @Test
    void createsEditsAndDeletes_andTheStoreFollowsAtOnce() throws Exception {
        UUID a = product(true);
        UUID b = product(true);

        JsonNode created = created(input("  " + TITLE + "  ", true, a, b));
        assertThat(created.path("title").asText()).isEqualTo(TITLE);
        assertThat(store()).containsExactly(Map.entry(TITLE, List.of(a.toString(), b.toString())));

        // troca de ordem, nome novo
        JsonNode edited = ok(put(created, input("Novo nome", true, b, a))).body();
        assertThat(edited.path("version").asInt()).isGreaterThan(created.path("version").asInt());
        assertThat(store()).containsExactly(Map.entry("Novo nome", List.of(b.toString(), a.toString())));

        // desligada: some da loja, guarda os produtos
        JsonNode off = ok(put(edited, input("Novo nome", false, b, a))).body();
        assertThat(store()).isEmpty();
        assertThat(get(ADMIN).body().get(0).path("productIds")).hasSize(2);

        Res deleted = call("DELETE", url(off) + "?version=" + off.path("version").asInt(), admin.token(), null, Map.of());
        assertThat(deleted.status()).isEqualTo(204);
        assertThat(get(ADMIN).body()).isEmpty();
        assertThat(auditLog.findAll()).extracting(row -> row.getAction())
                .contains("LAUNCH_CREATED", "LAUNCH_UPDATED", "LAUNCH_DELETED");
    }

    @Test
    void theStoreGetsTheNewestFirst_withoutInactiveProductsOrEmptyOnes() throws Exception {
        UUID active = product(true);
        created(input("Antiga", true, active, product(false)));
        clock.advance(Duration.ofMinutes(1));
        created(input("Só inativos", true, product(false)));
        created(input("Sem produtos", true));
        clock.advance(Duration.ofMinutes(1));
        created(input("Nova", true, active));

        assertThat(store()).containsExactly(
                Map.entry("Nova", List.of(active.toString())), Map.entry("Antiga", List.of(active.toString())));
        Res res = call("GET", STORE, null, null, Map.of());
        assertThat(res.headers().get("Cache-Control")).isEqualTo("max-age=60, public");
    }

    @Test
    void refusesInvalidInput() throws Exception {
        UUID a = product(true);

        assertThat(create(input(" ", null, a, a))).satisfies(res -> {
            assertThat(res.status()).isEqualTo(400);
            assertThat(res.fields()).containsExactlyInAnyOrder("title", "active", "productIds");
        });
        assertThat(create(input("<b>x</b>", true, UUID.randomUUID())).fields())
                .containsExactlyInAnyOrder("title", "productIds");
        assertThat(launches.count()).isZero();
    }

    @Test
    void stopsAtEight() throws Exception {
        for (int i = 0; i < 8; i++) {
            created(input("Novidade " + i, false));
        }
        assertThat(create(input("Nona", false)).fields()).containsExactly("title");
    }

    @Test
    void refusesAnOldOrMissingVersion() throws Exception {
        JsonNode created = created(input(TITLE, true));
        ok(put(created, input("Outra pessoa editou", true)));

        assertThat(put(created, input("Desatualizada", true)).code()).isEqualTo("version_conflict");
        assertThat(call("DELETE", url(created), admin.token(), null, Map.of()).status()).isEqualTo(428);
        assertThat(get(ADMIN).body().get(0).path("title").asText()).isEqualTo("Outra pessoa editou");
    }

    @Test
    void theSameKeyDoesNotCreateTwice_andNoKeyIsRefused() throws Exception {
        String key = newKey();
        Map<String, Object> input = input(TITLE, true);
        JsonNode first = call("POST", ADMIN, admin.token(), input, Map.of("Idempotency-Key", key)).body();
        JsonNode again = call("POST", ADMIN, admin.token(), input, Map.of("Idempotency-Key", key)).body();

        assertThat(again.path("id")).isEqualTo(first.path("id"));
        assertThat(launches.count()).isEqualTo(1);
        assertThat(call("POST", ADMIN, admin.token(), input, Map.of()).status()).isBetween(400, 499);
    }

    @Test
    void onlyAdministratorsManage() throws Exception {
        String user = signIn(Role.USER).token();
        for (String method : List.of("GET", "POST")) {
            assertThat(call(method, ADMIN, null, input(TITLE, true), Map.of()).status()).isEqualTo(401);
            assertThat(call(method, ADMIN, user, input(TITLE, true), Map.of()).status()).isIn(403, 404);
        }
        String one = ADMIN + "/" + UUID.randomUUID();
        for (String method : List.of("PUT", "DELETE")) {
            assertThat(call(method, one, null, input(TITLE, true), Map.of()).status()).isEqualTo(401);
            assertThat(call(method, one, user, input(TITLE, true), Map.of()).status()).isIn(403, 404);
        }
        assertThat(launches.count()).isZero();
    }

    // ───────────────────────────── auxiliares ─────────────────────────────

    private static Map<String, Object> input(String title, Boolean active, UUID... productIds) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("title", title);
        input.put("active", active);
        input.put("productIds", List.of(productIds));
        return input;
    }

    private Res create(Map<String, Object> input) throws Exception {
        return call("POST", ADMIN, admin.token(), input, Map.of("Idempotency-Key", newKey()));
    }

    private JsonNode created(Map<String, Object> input) throws Exception {
        Res res = create(input);
        assertThat(res.status()).as(String.valueOf(res.body())).isEqualTo(201);
        return res.body();
    }

    private Res put(JsonNode launch, Map<String, Object> input) throws Exception {
        input.put("version", launch.path("version").asInt());
        return call("PUT", url(launch), admin.token(), input, Map.of());
    }

    private static Res ok(Res res) {
        assertThat(res.status()).as(String.valueOf(res.body())).isEqualTo(200);
        return res;
    }

    private static String url(JsonNode launch) {
        return ADMIN + "/" + launch.path("id").asText();
    }

    private List<Map.Entry<String, List<String>>> store() throws Exception {
        List<Map.Entry<String, List<String>>> result = new ArrayList<>();
        call("GET", STORE, null, null, Map.of()).body().path("launches").forEach(launch -> {
            List<String> ids = new ArrayList<>();
            launch.path("productIds").forEach(id -> ids.add(id.asText()));
            result.add(Map.entry(launch.path("title").asText(), ids));
        });
        return result;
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
