package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.concurrency.IdempotencyService;
import com.example.fausto_importados_api.dto.launch.LaunchDetail;
import com.example.fausto_importados_api.dto.launch.LaunchInput;
import com.example.fausto_importados_api.services.LaunchService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Novidades no painel. Apenas administradores. */
@RestController
@RequestMapping("/api/admin/launches")
@PreAuthorize("hasRole('ADMIN')")
public class LaunchController {

    private final LaunchService launches;
    private final IdempotencyService idempotency;

    public LaunchController(LaunchService launches, IdempotencyService idempotency) {
        this.launches = launches;
        this.idempotency = idempotency;
    }

    @GetMapping
    public List<LaunchDetail> list() {
        return launches.list();
    }

    @PostMapping
    public ResponseEntity<?> create(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String idempotencyKey,
            @RequestBody LaunchInput input
    ) {
        return idempotency.execute(idempotencyKey, "launches.create", input,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(launches.create(input)));
    }

    @PutMapping("/{id}")
    public LaunchDetail update(@PathVariable UUID id, @RequestBody LaunchInput input) {
        return launches.update(id, input);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam(required = false) Long version) {
        launches.delete(id, version);
        return ResponseEntity.noContent().build();
    }
}
