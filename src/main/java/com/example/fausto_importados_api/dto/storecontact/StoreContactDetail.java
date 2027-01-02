package com.example.fausto_importados_api.dto.storecontact;

import java.time.Instant;

/**
 * O WhatsApp da loja no painel.
 *
 * @param confirmedAt quando o número atual passou no teste; nulo = nunca testado
 * @param test        teste em andamento, ou nulo
 * @param version     a que o painel leu, devolvida em cada alteração
 */
public record StoreContactDetail(String whatsapp, Instant confirmedAt, Test test, Long version) {

    /** O código vai para o painel, que monta com ele a mensagem enviada ao número. Evita engano, não é um segredo. */
    public record Test(String whatsapp, String code, Instant expiresAt) {
    }
}
