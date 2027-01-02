package com.example.fausto_importados_api.controller;

import com.example.fausto_importados_api.dto.storecontact.PublicStoreContact;
import com.example.fausto_importados_api.dto.storecontact.StoreContactDetail;
import com.example.fausto_importados_api.dto.storecontact.StoreContactRequests;
import com.example.fausto_importados_api.security.reauth.RequiresReauth;
import com.example.fausto_importados_api.services.StoreContactService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** WhatsApp da loja: leitura pública; troca só por administradores, com 2FA e depois de um teste no próprio número. */
@RestController
public class StoreContactController {

    private final StoreContactService contact;

    public StoreContactController(StoreContactService contact) {
        this.contact = contact;
    }

    @GetMapping("/api/store-contact")
    public ResponseEntity<PublicStoreContact> published() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(StoreContactService.TTL).cachePublic())
                .body(contact.published());
    }

    @GetMapping("/api/admin/store-contact")
    @PreAuthorize("hasRole('ADMIN')")
    public StoreContactDetail detail() {
        return contact.detail();
    }

    /** Começa (ou recomeça) o teste de um número. A loja continua com o atual. */
    @PutMapping("/api/admin/store-contact/test")
    @PreAuthorize("hasRole('ADMIN')")
    @RequiresReauth
    public StoreContactDetail startTest(@RequestBody StoreContactRequests.StartTest input) {
        return contact.startTest(input);
    }

    /** Com o código recebido, o número testado passa a valer na loja. */
    @PutMapping("/api/admin/store-contact")
    @PreAuthorize("hasRole('ADMIN')")
    @RequiresReauth
    public StoreContactDetail confirm(@RequestBody StoreContactRequests.Confirm input) {
        return contact.confirm(input);
    }
}
