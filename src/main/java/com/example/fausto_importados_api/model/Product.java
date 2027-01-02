package com.example.fausto_importados_api.model;

import com.example.fausto_importados_api.model.enums.Category;
import com.example.fausto_importados_api.model.enums.OlfactiveFamily;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue
    private UUID id;

    @NotBlank(message = "Name is mandatory!")
    @Column(nullable = false, length = 150)
    private String name;

    @NotBlank(message = "Brand is mandatory!")
    @Column(nullable = false, length = 100)
    private String brand;

    @NotBlank(message = "Description is mandatory!")
    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @NotNull(message = "OlfactiveFamily is mandatory!")
    @Column(name = "olfactive_family", nullable = false)
    private String olfactiveFamily;

    @NotNull(message = "Category is mandatory!")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @NotBlank(message = "Size is mandatory!")
    @Column(nullable = false, length = 50)
    private String size;

    @NotNull(message = "Price is mandatory!")
    @Positive
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Positive
    @Column(name = "original_price", precision = 10, scale = 2)
    private BigDecimal originalPrice;

    @NotBlank(message = "Image is mandatory")
    @Column(nullable = false, columnDefinition = "TEXT")
    private String image;

    @NotNull
    @Column(nullable = false)
    private Boolean featured = false;

    /** Body splash, e não perfume. O gênero continua em {@link #category}. */
    @NotNull
    @Column(name = "body_splash", nullable = false)
    private Boolean bodySplash = false;

    @NotNull(message = "In stock is mandatory")
    @Column(name = "in_stock", nullable = false)
    private Boolean inStock;

    // Quantidade disponível em estoque.
    // Quando chegar a 0, inStock é automaticamente marcado como false no service.
    @NotNull(message = "Stock quantity is mandatory")
    @Min(value = 0, message = "Stock quantity cannot be negative")
    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity = 0;

    @NotNull
    @Column(nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Lock otimista. As baixas de estoque (update direto no banco) também a incrementam. */
    @Version
    @Column(nullable = false)
    private Long version;

    /** Quantas unidades um cliente pode pedir agora. */
    public int sellableQuantity() {
        return Boolean.TRUE.equals(inStock) && stockQuantity != null ? stockQuantity : 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Product product)) return false;
        return id != null && id.equals(product.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}