package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.dto.priceranges.PriceRangesDetail;
import com.example.fausto_importados_api.dto.priceranges.PublicPriceRanges;
import com.example.fausto_importados_api.services.PriceRangesService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Faixas de preço dos botões "Presente" e "Luxo": leitura pública, edição só por administradores. */
@RestController
public class PriceRangesController {

    private final PriceRangesService ranges;

    public PriceRangesController(PriceRangesService ranges) {
        this.ranges = ranges;
    }

    @GetMapping("/api/price-ranges")
    public ResponseEntity<PublicPriceRanges> published() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(PriceRangesService.TTL).cachePublic())
                .body(ranges.published());
    }

    @GetMapping("/api/admin/price-ranges")
    @PreAuthorize("hasRole('ADMIN')")
    public PriceRangesDetail detail() {
        return ranges.detail();
    }

    @PutMapping("/api/admin/price-ranges")
    @PreAuthorize("hasRole('ADMIN')")
    public PriceRangesDetail update(@RequestBody PriceRangesDetail input) {
        return ranges.update(input);
    }
}
