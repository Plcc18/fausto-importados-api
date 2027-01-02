package com.example.fausto_importados_api.services.exception;

import com.example.fausto_importados_api.concurrency.ApiProblemException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/** 409 {@value #CODE}: o cliente pediu mais do que há. A resposta leva {@code items}, para a loja ajustar a sacola. */
public class OutOfStockException extends ApiProblemException {

    public static final String CODE = "insufficient_stock";

    private final transient List<Shortage> items;

    public OutOfStockException(List<Shortage> items) {
        super(HttpStatus.CONFLICT, CODE, "Não há unidades suficientes de um dos produtos do pedido.");
        this.items = List.copyOf(items);
    }

    public List<Shortage> items() {
        return items;
    }

    /** @param available quantas unidades ainda podem ser pedidas (0 = esgotado) */
    public record Shortage(UUID productId, int available) {}
}
