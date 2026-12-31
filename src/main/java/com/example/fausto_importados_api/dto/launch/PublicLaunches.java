package com.example.fausto_importados_api.dto.launch;

import java.util.List;
import java.util.UUID;

/** As novidades que a loja mostra, na ordem de exibição. A loja cruza os ids com o catálogo que já carregou. */
public record PublicLaunches(List<Launch> launches) {

    public record Launch(UUID id, String title, List<UUID> productIds) {
    }
}
