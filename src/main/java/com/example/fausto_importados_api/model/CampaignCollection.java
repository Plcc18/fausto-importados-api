package com.example.fausto_importados_api.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Seção de produtos de uma campanha (ex.: "Ofertas Black Friday"). */
@Entity
@Table(name = "campaign_collections")
@Getter
@Setter
@NoArgsConstructor
public class CampaignCollection {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false, updatable = false)
    private Campaign campaign;

    @Column(nullable = false, length = 60)
    private String title;

    /** Identificador do link {@code /?colecao=<slug>}; único dentro da campanha (conferido pelo banco no commit). */
    @Column(nullable = false, length = 40)
    private String slug;

    @Column(nullable = false)
    private int position;

    /** Vale para os produtos sem desconto próprio; nulo = nenhum. */
    @Embedded
    private Discount discount;

    /** Em ordem de {@code position} quando lidos do banco. Troque a lista com {@link #replaceEntries}. */
    @Setter(AccessLevel.NONE)
    @ElementCollection
    @CollectionTable(name = "campaign_collection_products", joinColumns = @JoinColumn(name = "collection_id"))
    @OrderBy("position ASC")
    @BatchSize(size = 20) // uma consulta só para os produtos de todas as coleções de uma campanha
    private Set<CampaignProduct> products = new LinkedHashSet<>();

    /**
     * @param productIds na ordem de exibição, sem repetições; as posições são numeradas de 0 em diante
     */
    public void replaceProducts(List<UUID> productIds) {
        replaceEntries(productIds.stream().map(id -> new CampaignProduct(id, 0)).toList());
    }

    /** Como {@link #replaceProducts}, com o desconto de cada produto; vale a ordem da lista, não a {@code position}. */
    public void replaceEntries(List<CampaignProduct> entries) {
        if (entries.stream().map(CampaignProduct::productId).distinct().count() != entries.size()) {
            throw new IllegalArgumentException("A collection cannot list the same product twice");
        }
        products.clear();
        for (int index = 0; index < entries.size(); index++) {
            CampaignProduct entry = entries.get(index);
            products.add(new CampaignProduct(entry.productId(), index, entry.discount()));
        }
    }

    /** Coleção nova, ainda sem campanha, com o mesmo conteúdo. */
    CampaignCollection copy() {
        CampaignCollection copy = new CampaignCollection();
        copy.title = title;
        copy.slug = slug;
        copy.position = position;
        copy.discount = discount;
        copy.replaceEntries(products.stream()
                .sorted(Comparator.comparingInt(CampaignProduct::position))
                .toList());
        return copy;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CampaignCollection collection)) return false;
        return id != null && id.equals(collection.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
