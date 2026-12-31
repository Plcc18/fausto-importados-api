package com.example.fausto_importados_api.dto.priceranges;

import com.example.fausto_importados_api.dto.priceranges.PublicPriceRanges.Range;

/**
 * As faixas no painel, na leitura e na edição.
 *
 * @param version a que o painel leu, devolvida ao editar
 */
public record PriceRangesDetail(Range gift, Range luxury, Long version) {
}
