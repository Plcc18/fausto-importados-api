-- Preço promocional por campanha (T42; contrato em fausto-importados-web/docs/campanhas-contrato.md, §4.5).
-- Só acrescenta colunas opcionais: o que já existe fica sem desconto, e nada em products ou orders muda. O preço
-- promocional não é gravado: a API o calcula a partir do preço cadastrado enquanto a campanha está no ar.

-- Vale para todos os produtos da coleção que não têm desconto próprio nela
ALTER TABLE campaign_collections
  ADD COLUMN discount_type  VARCHAR(10),
  ADD COLUMN discount_value NUMERIC(10, 2),
  ADD CONSTRAINT chk_campaign_collections_discount CHECK (
    (discount_type IS NULL AND discount_value IS NULL)
    OR (discount_type IS NOT NULL AND discount_value IS NOT NULL
        AND ((discount_type = 'PERCENT' AND discount_value BETWEEN 1 AND 90 AND discount_value = trunc(discount_value))
             OR (discount_type = 'FIXED' AND discount_value > 0))));

ALTER TABLE campaign_collection_products
  ADD COLUMN discount_type  VARCHAR(10),
  ADD COLUMN discount_value NUMERIC(10, 2),
  ADD CONSTRAINT chk_campaign_collection_products_discount CHECK (
    (discount_type IS NULL AND discount_value IS NULL)
    OR (discount_type IS NOT NULL AND discount_value IS NOT NULL
        AND ((discount_type = 'PERCENT' AND discount_value BETWEEN 1 AND 90 AND discount_value = trunc(discount_value))
             OR (discount_type = 'FIXED' AND discount_value > 0))));
