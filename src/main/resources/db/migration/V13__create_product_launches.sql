-- Novidades: seções fixas da loja com nome próprio (ex.: "Coleção de Body Splash"), fora das campanhas.
-- Só cria tabelas novas: nada em products, orders ou campaigns muda.

CREATE TABLE product_launches (
  id          UUID PRIMARY KEY,
  title       VARCHAR(60) NOT NULL,
  -- desligada, some da loja sem perder os produtos
  active      BOOLEAN     NOT NULL,
  version     BIGINT      NOT NULL DEFAULT 0,
  -- a mais nova aparece primeiro
  created_at  TIMESTAMPTZ NOT NULL,
  updated_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE product_launch_items (
  launch_id   UUID    NOT NULL,
  position    INTEGER NOT NULL,
  product_id  UUID    NOT NULL,

  CONSTRAINT pk_product_launch_items PRIMARY KEY (launch_id, position),
  CONSTRAINT fk_product_launch_items_launch
    FOREIGN KEY (launch_id) REFERENCES product_launches (id) ON DELETE CASCADE,
  -- sem cascata: produtos têm exclusão lógica
  CONSTRAINT fk_product_launch_items_product FOREIGN KEY (product_id) REFERENCES products (id),
  -- conferida no commit: ao reordenar, dois produtos trocam de posição um de cada vez
  CONSTRAINT uq_product_launch_items_product UNIQUE (launch_id, product_id) DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT chk_product_launch_items_position CHECK (position >= 0)
);

-- Cobre a FK do produto
CREATE INDEX idx_product_launch_items_product ON product_launch_items (product_id);
