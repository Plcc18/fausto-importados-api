package com.example.fausto_importados_api.dto.storecontact;

/** Corpos enviados pelo painel. */
public final class StoreContactRequests {

    private StoreContactRequests() {
    }

    public record StartTest(String whatsapp, Long version) {
    }

    public record Confirm(String code, Long version) {
    }
}
