package com.example.fausto_importados_api.dto.auth;

import com.example.fausto_importados_api.model.Product;
import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.model.enums.OlfactiveFamily;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record ProductResponseDTO(
        UUID id,
        String name,
        String brand,
        String description,
        String olfactiveFamily,
        Category category,
        String size,
        BigDecimal price,
        BigDecimal originalPrice,
        String image,
        Boolean featured,
        Boolean bodySplash,
        Boolean inStock,
        Boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,

        // Quantas unidades a loja deixa pedir. Ausente quando há mais que LOW_STOCK: o estoque não é divulgado
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Integer availableQuantity,

        // Só para administradores (ausentes na resposta pública)
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Integer stockQuantity,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        Long version
) {
    /** Até aqui a loja recebe a quantidade, para limitar a escolha; acima, só a criação do pedido confere. */
    static final int LOW_STOCK = 5;

    public static ProductResponseDTO fromProduct(Product product, boolean admin) {
        return new ProductResponseDTO(
                product.getId(),
                product.getName(),
                product.getBrand(),
                product.getDescription(),
                product.getOlfactiveFamily(),
                product.getCategory(),
                product.getSize(),
                product.getPrice(),
                product.getOriginalPrice(),
                product.getImage(),
                product.getFeatured(),
                product.getBodySplash(),
                product.getInStock(),
                product.getActive(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                product.sellableQuantity() <= LOW_STOCK ? product.sellableQuantity() : null,
                admin ? product.getStockQuantity() : null,
                admin ? product.getVersion() : null
        );
    }
}