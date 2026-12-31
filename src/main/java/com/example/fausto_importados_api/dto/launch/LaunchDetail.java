package com.example.fausto_importados_api.dto.launch;

import com.example.fausto_importados_api.model.ProductLaunch;

import java.util.List;
import java.util.UUID;

/** Uma novidade como o painel a vê. */
public record LaunchDetail(UUID id, String title, boolean active, List<UUID> productIds, Long version) {

    /** Dentro de uma transação, ou com os produtos já carregados. */
    public static LaunchDetail from(ProductLaunch launch) {
        return new LaunchDetail(launch.getId(), launch.getTitle(), launch.isActive(),
                List.copyOf(launch.getProductIds()), launch.getVersion());
    }
}
