-- B11/R10: SaaS Billing Agreements
CREATE TABLE cs_billing_agreement (
    id VARCHAR(36) PRIMARY KEY,
    entity_id VARCHAR(36) NOT NULL,
    commerce_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    unit_price NUMERIC(18,4) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'PEN',
    valid_from BIGINT NOT NULL,
    valid_until BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'SYNTHETIC')),
    created_at BIGINT NOT NULL,
    FOREIGN KEY(entity_id) REFERENCES cs_entity(id),
    FOREIGN KEY(commerce_id, entity_id) REFERENCES cs_commerce(id, entity_id)
);

ALTER TABLE cs_billing_event ADD COLUMN commerce_id VARCHAR(36);
ALTER TABLE cs_billing_event ADD COLUMN currency VARCHAR(3) DEFAULT 'PEN';
