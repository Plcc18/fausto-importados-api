package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.dto.launch.PublicLaunches;
import com.example.fausto_importados_api.services.LaunchService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** As novidades da página inicial. Público: não exige autenticação. */
@RestController
@RequestMapping("/api/launches")
public class PublicLaunchController {

    private final LaunchService launches;

    public PublicLaunchController(LaunchService launches) {
        this.launches = launches;
    }

    @GetMapping
    public ResponseEntity<PublicLaunches> list() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(LaunchService.TTL).cachePublic())
                .body(launches.published());
    }
}
