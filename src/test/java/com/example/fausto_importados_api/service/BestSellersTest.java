package com.example.fausto_importados_api.service;

import com.example.fausto_importados_api.repository.OrderRepository;
import com.example.fausto_importados_api.services.BestSellers;
import com.example.fausto_importados_api.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BestSellersTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-31T12:00:00Z"));
    private final BestSellers bestSellers = new BestSellers(orders, clock);

    @Test
    void queriesTheDatabaseOnlyWhenTheRankingExpires() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(orders.findBestSellers(any(), any(), any())).thenReturn(List.of(first), List.of(second));

        assertThat(bestSellers.get()).containsExactly(first);
        clock.advance(BestSellers.TTL.minus(Duration.ofSeconds(1)));
        assertThat(bestSellers.get()).containsExactly(first);
        verify(orders, times(1)).findBestSellers(any(), any(), any());

        clock.advance(Duration.ofSeconds(1));
        assertThat(bestSellers.get()).containsExactly(second);
    }

    @Test
    void aFailureIsNotKept() {
        UUID id = UUID.randomUUID();
        when(orders.findBestSellers(any(), any(), any()))
                .thenThrow(new IllegalStateException("banco fora")).thenReturn(List.of(id));

        assertThatThrownBy(bestSellers::get).isInstanceOf(IllegalStateException.class);
        assertThat(bestSellers.get()).containsExactly(id);
    }
}
