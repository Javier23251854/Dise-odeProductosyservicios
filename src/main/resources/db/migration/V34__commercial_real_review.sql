-- Manual review metadata; declarations are not external attestations.
ALTER TABLE cs_supplier_reference_link ADD COLUMN reviewed_by VARCHAR(36);
ALTER TABLE cs_supplier_reference_link ADD COLUMN reviewed_at BIGINT;
ALTER TABLE cs_catalog_reference_link ADD COLUMN reviewed_by VARCHAR(36);
ALTER TABLE cs_catalog_reference_link ADD COLUMN reviewed_at BIGINT;
ALTER TABLE cs_supplier_reference_link ADD COLUMN account_declared_by VARCHAR(36);
