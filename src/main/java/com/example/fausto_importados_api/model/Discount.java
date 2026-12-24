package com.example.fausto_importados_api.model;

import com.example.fausto_importados_api.model.enums.DiscountType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Desconto de uma campanha sobre o preço cadastrado (contrato §4.5). Também é o formato do JSON. O que chega do
 * painel só é confiável depois de conferido pelo {@code CampaignCollectionValidator}.
 */
@Embeddable
public record Discount(
        @Enumerated(EnumType.STRING) @Column(name = "discount_type", length = 10) DiscountType type,
        @Column(name = "discount_value", precision = 10, scale = 2) BigDecimal value
) {

    /** 20 e 20.00 são o mesmo desconto: guarda sempre com as casas do banco. Valores que não cabem ficam como vieram. */
    public Discount {
        if (value != null && fitsTheDatabase(value)) {
            value = value.setScale(2, RoundingMode.UNNECESSARY);
        }
    }

    /** No máximo 8 dígitos inteiros e 2 casas decimais, como o {@code NUMERIC(10,2)}. */
    public static boolean fitsTheDatabase(BigDecimal value) {
        BigDecimal plain = value.stripTrailingZeros();
        return plain.scale() <= 2 && (long) plain.precision() - plain.scale() <= 8;
    }

    /**
     * O preço com o desconto, em centavos inteiros (meio centavo arredonda para cima).
     *
     * @return nulo se o desconto não cabe nesse preço (zeraria, ou não mudaria nada): vale então o preço cadastrado
     */
    public BigDecimal applyTo(BigDecimal price) {
        BigDecimal discounted = switch (type) {
            case PERCENT -> price.multiply(BigDecimal.valueOf(100).subtract(value)).movePointLeft(2);
            case FIXED -> price.subtract(value);
        };
        BigDecimal rounded = discounted.setScale(2, RoundingMode.HALF_UP);
        return rounded.signum() > 0 && rounded.compareTo(price) < 0 ? rounded : null;
    }
}
