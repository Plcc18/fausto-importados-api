-- 1) Produto que é body splash. O gênero continua na categoria: um body splash também é feminino, masculino ou unissex.
ALTER TABLE products ADD COLUMN body_splash BOOLEAN NOT NULL DEFAULT false;

-- 2) Faixas de preço dos botões "Presente" e "Luxo" da loja. Uma linha só, já com os valores que a loja usava.
CREATE TABLE price_ranges (
  id          INTEGER PRIMARY KEY,
  gift_min    NUMERIC(10, 2),
  gift_max    NUMERIC(10, 2),
  luxury_min  NUMERIC(10, 2),
  luxury_max  NUMERIC(10, 2),
  version     BIGINT      NOT NULL DEFAULT 0,
  updated_at  TIMESTAMPTZ NOT NULL,

  CONSTRAINT chk_price_ranges_single CHECK (id = 1),
  -- nulo = sem limite daquele lado; a comparação com nulo não recusa
  CONSTRAINT chk_price_ranges_gift CHECK (gift_min >= 0 AND gift_max >= 0 AND gift_min <= gift_max),
  CONSTRAINT chk_price_ranges_luxury CHECK (luxury_min >= 0 AND luxury_max >= 0 AND luxury_min <= luxury_max)
);

INSERT INTO price_ranges (id, gift_min, gift_max, luxury_min, luxury_max, updated_at)
VALUES (1, 20, 100, 200, NULL, now());
