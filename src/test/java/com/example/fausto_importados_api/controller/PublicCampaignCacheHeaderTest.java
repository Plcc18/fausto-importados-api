package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.services.ActiveCampaignCache;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicCampaignCacheHeaderTest {

    /** O início ou o fim pode passar entre ler o cache e montar a resposta: o navegador não pode guardá-la. */
    @Test
    void aChangeThatHasJustPassedIsNotCachedByTheBrowser() {
        Instant now = Instant.parse("2026-11-27T03:00:00Z");
        ActiveCampaignCache cache = mock(ActiveCampaignCache.class);
        when(cache.get()).thenReturn(new ActiveCampaignCache.Snapshot(null, now.minusMillis(1), "\"etag\""));
        // o controller só usa o cache nesta rota
        var controller = new PublicCampaignController(cache, Clock.fixed(now, ZoneOffset.UTC));

        var response = controller.active();

        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("max-age=0, public");
    }
}
