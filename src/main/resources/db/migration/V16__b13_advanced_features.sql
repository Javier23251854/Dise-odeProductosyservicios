-- B13: Ampliaciones condicionadas (Reprogramación, Garantías, Reposición)

-- 1. Reprogramación
CREATE TABLE IF NOT EXISTS cs_servicing_restructure (
  id VARCHAR(36) PRIMARY KEY,
  entity_id VARCHAR(36) NOT NULL,
  account_id VARCHAR(36) NOT NULL REFERENCES cs_servicing_account(id),
  new_principal NUMERIC(18,2) NOT NULL,
  new_policy_id VARCHAR(60) NOT NULL,
  proposed_json TEXT NOT NULL,
  status VARCHAR(20) NOT NULL CHECK(status IN ('PROPOSED', 'APPROVED', 'REJECTED')),
  created_by VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  created_at BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

-- 2. Garantías
CREATE TABLE IF NOT EXISTS cs_collateral (
  id VARCHAR(36) PRIMARY KEY,
  entity_id VARCHAR(36) NOT NULL,
  commerce_id VARCHAR(36) NOT NULL REFERENCES cs_commerce(id),
  description VARCHAR(200) NOT NULL,
  valuation NUMERIC(18,2) NOT NULL CHECK(valuation>=0),
  currency VARCHAR(3) NOT NULL CHECK(currency='PEN'),
  status VARCHAR(20) NOT NULL CHECK(status IN ('ACTIVA', 'EJECUTADA', 'LIBERADA')),
  created_by VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  created_at BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE TABLE IF NOT EXISTS cs_credit_collateral (
  credit_id VARCHAR(36) NOT NULL REFERENCES cs_originated_credit(id),
  collateral_id VARCHAR(36) NOT NULL REFERENCES cs_collateral(id),
  entity_id VARCHAR(36) NOT NULL,
  linked_at BIGINT NOT NULL,
  PRIMARY KEY(credit_id, collateral_id),
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

-- 3. Reposición Sugerida
CREATE TABLE IF NOT EXISTS cs_replenishment_suggestion (
  id VARCHAR(36) PRIMARY KEY,
  entity_id VARCHAR(36) NOT NULL,
  commerce_id VARCHAR(36) NOT NULL REFERENCES cs_commerce(id),
  supplier_id VARCHAR(36) NOT NULL,
  product_id VARCHAR(36) NOT NULL REFERENCES cs_catalog_item(id),
  suggested_quantity NUMERIC(18,3) NOT NULL CHECK(suggested_quantity>0),
  reason VARCHAR(200) NOT NULL,
  created_at BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);
