package com.example.fausto_importados_api.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Novidade: seção fixa da loja, com nome próprio e produtos escolhidos no painel. Não depende de campanha. */
@Entity
@Table(name = "product_launches")
@Getter
@Setter
@NoArgsConstructor
public class ProductLaunch {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, length = 60)
    private String title;

    /** Desligada, some da loja sem perder os produtos. */
    @Column(nullable = false)
    private boolean active;

    /** Na ordem de exibição, sem repetições. */
    @ElementCollection
    @CollectionTable(name = "product_launch_items", joinColumns = @JoinColumn(name = "launch_id"))
    @OrderColumn(name = "position", nullable = false)
    @Column(name = "product_id", nullable = false)
    private List<UUID> productIds = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ProductLaunch launch)) return false;
        return id != null && id.equals(launch.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
