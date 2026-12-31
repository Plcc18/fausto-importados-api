package com.example.fausto_importados_api.dto.launch;

import java.util.List;
import java.util.UUID;

/**
 * @param productIds na ordem de exibição
 * @param version    a que o painel leu; só na edição
 */
public record LaunchInput(String title, Boolean active, List<UUID> productIds, Long version) {
}
