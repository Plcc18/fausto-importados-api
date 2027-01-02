-- Número de WhatsApp da loja, trocado no painel. Uma linha só, já com o número que a loja usava.
CREATE TABLE store_contact (
  id                     INTEGER PRIMARY KEY,
  whatsapp               VARCHAR(13) NOT NULL,
  whatsapp_confirmed_at  TIMESTAMPTZ,
  -- teste em andamento: o número só passa a valer com o código recebido nele
  pending_whatsapp       VARCHAR(13),
  pending_code           VARCHAR(6),
  pending_expires_at     TIMESTAMPTZ,
  version                BIGINT      NOT NULL DEFAULT 0,
  updated_at             TIMESTAMPTZ NOT NULL,

  CONSTRAINT chk_store_contact_single CHECK (id = 1),
  CONSTRAINT chk_store_contact_whatsapp CHECK (whatsapp ~ '^55[0-9]{10,11}$'),
  CONSTRAINT chk_store_contact_pending CHECK (
    (pending_whatsapp IS NULL AND pending_code IS NULL AND pending_expires_at IS NULL)
    OR (pending_whatsapp IS NOT NULL AND pending_code IS NOT NULL AND pending_expires_at IS NOT NULL
        AND pending_whatsapp ~ '^55[0-9]{10,11}$')
  )
);

INSERT INTO store_contact (id, whatsapp, updated_at) VALUES (1, '5585996375030', now());
