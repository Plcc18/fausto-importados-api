package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.model.enums.CampaignStatus;
import com.example.fausto_importados_api.model.enums.Role;
import com.example.fausto_importados_api.security.reauth.RequiresReauth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Quem alcança cada rota administrativa de campanhas e quais pedem o segundo fator. A lista é conferida contra as
 * rotas registradas na aplicação: rota nova só passa depois de entrar aqui, com o acesso testado.
 */
class CampaignAccessApiTest extends CampaignApiTestSupport {

    private static final List<String> ROUTES = List.of(
            "GET /api/admin/campaigns",
            "POST /api/admin/campaigns",
            "GET /api/admin/campaigns/{id}",
            "PUT /api/admin/campaigns/{id}",
            "DELETE /api/admin/campaigns/{id}",
            "GET /api/admin/campaigns/{id}/history",
            "GET /api/admin/campaigns/{id}/preview",
            "POST /api/admin/campaigns/{id}/publish",
            "POST /api/admin/campaigns/{id}/activate-now",
            "POST /api/admin/campaigns/{id}/disable",
            "POST /api/admin/campaigns/{id}/reactivate",
            "POST /api/admin/campaigns/{id}/archive",
            "POST /api/admin/campaigns/{id}/duplicate");

    /** O PUT de uma campanha publicada também pede, mas decide no serviço (ver CampaignAdminApiTest). */
    private static final Set<String> ALWAYS_NEED_THE_SECOND_FACTOR = Set.of(
            "DELETE /api/admin/campaigns/{id}",
            "POST /api/admin/campaigns/{id}/publish",
            "POST /api/admin/campaigns/{id}/activate-now",
            "POST /api/admin/campaigns/{id}/reactivate",
            "POST /api/admin/campaigns/{id}/archive");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    static List<String> routes() {
        return ROUTES;
    }

    @Test
    void theListedRoutesAreExactlyTheOnesTheApplicationHas() {
        assertThat(registered().keySet()).containsExactlyInAnyOrderElementsOf(ROUTES);
    }

    @Test
    void onlyTheActionsThatPutOrTakeContentForGoodAreMarkedForTheSecondFactor() {
        Set<String> marked = registered().entrySet().stream()
                .filter(route -> route.getValue().hasMethodAnnotation(RequiresReauth.class))
                .map(Map.Entry::getKey)
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(marked).containsExactlyInAnyOrderElementsOf(ALWAYS_NEED_THE_SECOND_FACTOR);
    }

    @ParameterizedTest
    @MethodSource("routes")
    void onlyAdministratorsReachTheRoute(String route) throws Exception {
        String id = stored(CampaignStatus.DRAFT, 0, days(1), days(5));
        var before = detail(id);
        Admin customer = signIn(Role.USER);
        String method = route.split(" ")[0];
        String url = route.split(" ")[1].replace("{id}", id) + (method.equals("DELETE") ? "?version=0" : "");
        Map<String, Object> body = Map.of("name", "Invasão", "version", 0);
        Map<String, String> headers = Map.of("Idempotency-Key", newKey());

        assertThat(call(method, url, null, body, headers).status()).as("sem login").isEqualTo(401);
        assertThat(call(method, url, "isto.nao.e-um-jwt", body, headers).status()).as("token falso").isEqualTo(401);
        // quem está logado sem ser admin não fica sabendo que a rota existe
        assertThat(call(method, url, customer.token(), body, headers).status()).as("cliente").isEqualTo(404);

        assertThat(campaigns.count()).isEqualTo(1);
        assertThat(detail(id)).isEqualTo(before);
    }

    // ───────────────────────────── helpers ─────────────────────────────

    /** "MÉTODO caminho" de cada rota de campanhas registrada, com o método que a atende. */
    private Map<String, HandlerMethod> registered() {
        return mappings.getHandlerMethods().entrySet().stream()
                .flatMap(entry -> entry.getKey().getPatternValues().stream()
                        .filter(pattern -> pattern.equals(BASE) || pattern.startsWith(BASE + "/"))
                        .flatMap(pattern -> entry.getKey().getMethodsCondition().getMethods().stream()
                                .map(method -> Map.entry(method + " " + pattern, entry.getValue()))))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
