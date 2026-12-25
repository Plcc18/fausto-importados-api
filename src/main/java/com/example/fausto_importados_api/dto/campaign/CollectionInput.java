package com.example.fausto_importados_api.dto.campaign;

import com.example.fausto_importados_api.model.Discount;
import java.util.List;
import java.util.UUID;

/**
 * Uma coleção enviada pelo painel.
 *
 * @param id       nulo = coleção nova
 * @param position ordem de exibição; ausente = o lugar dela na lista
 * @param discount vale para os produtos sem desconto próprio; nulo = nenhum
 * @param products ausente = nenhum
 */
public record CollectionInput(UUID id, String title, String slug, Integer position, Discount discount,
                              List<Product> products) {

    /**
     * @param position ordem dentro da coleção; ausente = o lugar na lista
     * @param discount substitui o da coleção para este produto; nulo = vale o da coleção
     */
    public record Product(UUID productId, Integer position, Discount discount) {
    }
}
