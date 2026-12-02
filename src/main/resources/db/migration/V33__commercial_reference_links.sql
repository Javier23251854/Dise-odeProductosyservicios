-- Explicit onboarding links. Neither association authorizes orders or financing.
CREATE TABLE cs_supplier_reference_link (
    entity_id VARCHAR(36) NOT NULL,
    supplier_id VARCHAR(36) NOT NULL,
    revision VARCHAR(16) NOT NULL REFERENCES cs_commercial_reference_snapshot(revision),
    company_id VARCHAR(64) NOT NULL,
    identity_ref VARCHAR(100) NOT NULL,
    supplier_version BIGINT NOT NULL,
    actor_id VARCHAR(36) NOT NULL,
    created_at BIGINT NOT NULL,
    PRIMARY KEY (entity_id,supplier_id),
    UNIQUE (entity_id,revision,company_id),
    FOREIGN KEY (supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id)
);
CREATE TABLE cs_catalog_reference_link (
    entity_id VARCHAR(36) NOT NULL,
    supplier_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    listing_id VARCHAR(64) NOT NULL,
    variant_id VARCHAR(64) NOT NULL,
    packaging_id VARCHAR(64) NOT NULL,
    price_evidence_ref VARCHAR(100) NOT NULL,
    stock_evidence_ref VARCHAR(100) NOT NULL,
    catalog_version BIGINT NOT NULL,
    actor_id VARCHAR(36) NOT NULL,
    created_at BIGINT NOT NULL,
    PRIMARY KEY (entity_id,product_id),
    UNIQUE (entity_id,supplier_id,packaging_id),
    FOREIGN KEY (entity_id,supplier_id) REFERENCES cs_supplier_reference_link(entity_id,supplier_id),
    FOREIGN KEY (product_id,entity_id) REFERENCES cs_catalog_item(id,entity_id)
);
