package com.example.fausto_importados_api.dto.priceranges;

import java.math.BigDecimal;

/** O que a loja recebe. */
public record PublicPriceRanges(Range gift, Range luxury) {

    /** Limites incluídos na faixa; nulo = sem limite daquele lado. */
    public record Range(BigDecimal min, BigDecimal max) {
    }
}
