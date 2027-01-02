package com.example.fausto_importados_api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** WhatsApp que recebe os pedidos e as dúvidas da loja: uma linha só. Números com DDI e DDD, só dígitos. */
@Entity
@Table(name = "store_contact")
@Getter
@Setter
@NoArgsConstructor
public class StoreContact {

    public static final int ID = 1;

    @Id
    private Integer id = ID;

    @Column(nullable = false, length = 13)
    private String whatsapp;

    /** Nulo = nunca testado pelo painel. */
    @Column(name = "whatsapp_confirmed_at")
    private Instant whatsappConfirmedAt;

    // Teste em andamento: os três campos juntos, ou nenhum
    @Column(name = "pending_whatsapp", length = 13)
    private String pendingWhatsapp;

    @Column(name = "pending_code", length = 6)
    private String pendingCode;

    @Column(name = "pending_expires_at")
    private Instant pendingExpiresAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
