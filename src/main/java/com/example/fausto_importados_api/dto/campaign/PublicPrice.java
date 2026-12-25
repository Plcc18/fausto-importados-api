package com.example.fausto_importados_api.dto.campaign;

import java.math.BigDecimal;
import java.util.UUID;

/** Preço de um produto enquanto a campanha está no ar, já calculado (contrato §5.4). */
public record PublicPrice(UUID productId, BigDecimal price) {
}
