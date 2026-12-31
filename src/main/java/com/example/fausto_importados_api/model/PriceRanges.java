package com.example.fausto_importados_api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** Faixas de preço dos botões "Presente" e "Luxo" da loja: uma linha só. Limite nulo = sem limite daquele lado. */
@Entity
@Table(name = "price_ranges")
@Getter
@Setter
@NoArgsConstructor
public class PriceRanges {

    public static final int ID = 1;

    @Id
    private Integer id = ID;

    @Column(name = "gift_min", precision = 10, scale = 2)
    private BigDecimal giftMin;

    @Column(name = "gift_max", precision = 10, scale = 2)
    private BigDecimal giftMax;

    @Column(name = "luxury_min", precision = 10, scale = 2)
    private BigDecimal luxuryMin;

    @Column(name = "luxury_max", precision = 10, scale = 2)
    private BigDecimal luxuryMax;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
