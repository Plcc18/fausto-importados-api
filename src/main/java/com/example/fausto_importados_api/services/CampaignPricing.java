package com.example.fausto_importados_api.services;

import com.example.fausto_importados_api.model.Campaign;
import com.example.fausto_importados_api.model.CampaignCollection;
import com.example.fausto_importados_api.model.CampaignProduct;
import com.example.fausto_importados_api.model.Discount;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A regra única do preço promocional (T42), usada tanto na resposta pública da campanha quanto na criação do pedido.
 *
 * <ul>
 *   <li>Parte sempre do preço cadastrado ({@code price}), que nunca é alterado.</li>
 *   <li>Numa coleção, o desconto próprio do produto substitui o da coleção.</li>
 *   <li>Descontos não se somam: em mais de uma coleção, vale o menor preço entre elas.</li>
 * </ul>
 *
 * <p>Quem chama decide se a campanha está no ar; aqui as datas não são conferidas.
 */
public final class CampaignPricing {

    private CampaignPricing() {
    }

    /**
     * @param campaign   com coleções e produtos carregados; nula = nenhum preço promocional
     * @param basePrices preço cadastrado dos produtos de interesse; os demais são ignorados
     * @return só os produtos que ficam mais baratos, na ordem de exibição
     */
    public static Map<UUID, BigDecimal> promotionalPrices(Campaign campaign, Map<UUID, BigDecimal> basePrices) {
        Map<UUID, BigDecimal> prices = new LinkedHashMap<>();
        if (campaign == null) {
            return prices;
        }
        campaign.getCollections().stream()
                .sorted(Comparator.comparingInt(CampaignCollection::getPosition))
                .forEach(collection -> collection.getProducts().stream()
                        .sorted(Comparator.comparingInt(CampaignProduct::position))
                        .forEach(product -> {
                            Discount discount = product.discount() != null
                                    ? product.discount() : collection.getDiscount();
                            BigDecimal base = basePrices.get(product.productId());
                            BigDecimal price = discount == null || base == null ? null : discount.applyTo(base);
                            if (price != null) {
                                prices.merge(product.productId(), price, BigDecimal::min);
                            }
                        }));
        return prices;
    }
}
