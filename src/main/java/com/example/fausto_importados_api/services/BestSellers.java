package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.model.enums.OrderStatus;
import com.example.fausto_importados_api.repository.OrderRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/**
 * Os produtos mais vendidos, do primeiro ao último, para a página inicial da loja.
 *
 * <p>Contam os pedidos concluídos criados nos últimos {@link #WINDOW}, inclusive os que o admin "zerou" no painel ou
 * no relatório: zerar só esconde o pedido daquelas telas, a venda aconteceu. A classificação fica em memória por
 * {@link #TTL}, para as visitas à loja não somarem os pedidos a cada vez.
 */
@Component
public class BestSellers {

    public static final Duration WINDOW = Duration.ofDays(90);
    /** Também é o {@code max-age} da rota pública. */
    public static final Duration TTL = Duration.ofMinutes(10);
    public static final int LIMIT = 20;

    private record Entry(List<UUID> productIds, Instant loadedAt) {

        // "antes de carregada" = o relógio voltou: não dá para confiar na validade
        boolean isFresh(Instant now) {
            return !now.isBefore(loadedAt) && now.isBefore(loadedAt.plus(TTL));
        }
    }

    private final OrderRepository orders;
    private final Clock clock;

    private volatile Entry entry;

    public BestSellers(OrderRepository orders, Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    public List<UUID> get() {
        Entry current = entry;
        if (current != null && current.isFresh(clock.instant())) {
            return current.productIds();
        }
        synchronized (this) { // uma consulta só, mesmo com muitas visitas chegando juntas
            Instant now = clock.instant();
            if (entry == null || !entry.isFresh(now)) {
                // created_at é gravado sem fuso, na hora local do servidor (@CreationTimestamp)
                LocalDateTime from = LocalDateTime.ofInstant(now.minus(WINDOW), ZoneId.systemDefault());
                entry = new Entry(List.copyOf(
                        orders.findBestSellers(OrderStatus.COMPLETED, from, PageRequest.of(0, LIMIT))), now);
            }
            return entry.productIds();
        }
    }
}
