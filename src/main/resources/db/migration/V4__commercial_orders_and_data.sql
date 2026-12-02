CREATE TABLE IF NOT EXISTS cs_commerce_profile (
 commerce_id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, display_name VARCHAR(100) NOT NULL, activity VARCHAR(80) NOT NULL,
 representation_ref VARCHAR(100) NOT NULL, representation_status VARCHAR(30) NOT NULL, version BIGINT NOT NULL,
 FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_supplier (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL REFERENCES cs_entity(id), display_name VARCHAR(100) NOT NULL,
 tax_reference VARCHAR(80) NOT NULL, agreement_ref VARCHAR(100) NOT NULL, agreement_from DATE NOT NULL, agreement_until DATE NOT NULL,
 refund_ref VARCHAR(100) NOT NULL, status VARCHAR(25) NOT NULL, version BIGINT NOT NULL, current_account_id VARCHAR(36), validated_version BIGINT,
 validation_refs VARCHAR(600), UNIQUE(id,entity_id), UNIQUE(entity_id,tax_reference));
CREATE TABLE IF NOT EXISTS cs_supplier_account (
 id VARCHAR(36) PRIMARY KEY, supplier_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, holder_reference VARCHAR(80) NOT NULL,
 account_cipher VARCHAR(2000) NOT NULL, currency VARCHAR(3) NOT NULL CHECK(currency='PEN'), created_at BIGINT NOT NULL,
 FOREIGN KEY(supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id), UNIQUE(id,supplier_id,entity_id));
CREATE TABLE IF NOT EXISTS cs_supplier_operator (
 supplier_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, account_id VARCHAR(36) NOT NULL, active BOOLEAN NOT NULL,
 PRIMARY KEY(supplier_id,account_id), FOREIGN KEY(supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id),
 FOREIGN KEY(account_id,entity_id) REFERENCES cs_membership(account_id,entity_id));
CREATE TABLE IF NOT EXISTS cs_catalog_item (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, supplier_id VARCHAR(36) NOT NULL, sku VARCHAR(40) NOT NULL, display_name VARCHAR(100) NOT NULL,
 base_unit VARCHAR(10) NOT NULL, presentation VARCHAR(20) NOT NULL, units_per_pack NUMERIC(18,3) NOT NULL CHECK(units_per_pack>0),
 price_net NUMERIC(18,2) NOT NULL CHECK(price_net>=0), tax_rate NUMERIC(8,6) NOT NULL CHECK(tax_rate>=0 AND tax_rate<=1),
 discount_rate NUMERIC(8,6) NOT NULL CHECK(discount_rate>=0 AND discount_rate<=1), eligible BOOLEAN NOT NULL,
 stock_base NUMERIC(18,3) NOT NULL CHECK(stock_base>=0), valid_until BIGINT NOT NULL, version BIGINT NOT NULL,
 FOREIGN KEY(supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id), UNIQUE(id,entity_id), UNIQUE(supplier_id,sku));
CREATE TABLE IF NOT EXISTS cs_commercial_order (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, commerce_id VARCHAR(36) NOT NULL, supplier_id VARCHAR(36) NOT NULL,
 current_revision BIGINT NOT NULL, status VARCHAR(25) NOT NULL, created_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 create_key VARCHAR(80) NOT NULL, create_hash VARCHAR(64) NOT NULL, UNIQUE(id,entity_id), UNIQUE(entity_id,create_key),
 FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id), FOREIGN KEY(supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_order_revision (
 order_id VARCHAR(36) NOT NULL, revision BIGINT NOT NULL, entity_id VARCHAR(36) NOT NULL, supplier_version BIGINT NOT NULL, account_id VARCHAR(36) NOT NULL,
 commerce_version BIGINT NOT NULL, declared_contribution NUMERIC(18,2) NOT NULL, shipping NUMERIC(18,2) NOT NULL,
 total NUMERIC(18,2) NOT NULL, eligible_total NUMERIC(18,2) NOT NULL, policy_id VARCHAR(60) NOT NULL, snapshot_json TEXT NOT NULL,
 created_at BIGINT NOT NULL, confirmed_at BIGINT, hold_until BIGINT, receipt_id VARCHAR(36),
 PRIMARY KEY(order_id,revision), FOREIGN KEY(order_id,entity_id) REFERENCES cs_commercial_order(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_order_line (
 order_id VARCHAR(36) NOT NULL, revision BIGINT NOT NULL, line_no INTEGER NOT NULL, product_id VARCHAR(36) NOT NULL,
 quantity NUMERIC(18,3) NOT NULL, base_quantity NUMERIC(18,3) NOT NULL, net NUMERIC(18,2) NOT NULL, tax NUMERIC(18,2) NOT NULL,
 total NUMERIC(18,2) NOT NULL, eligible_total NUMERIC(18,2) NOT NULL, PRIMARY KEY(order_id,revision,line_no),
 FOREIGN KEY(order_id,revision) REFERENCES cs_order_revision(order_id,revision));
CREATE TABLE IF NOT EXISTS cs_stock_hold (
 order_id VARCHAR(36) NOT NULL, revision BIGINT NOT NULL, product_id VARCHAR(36) NOT NULL REFERENCES cs_catalog_item(id),
 quantity_base NUMERIC(18,3) NOT NULL, expires_at BIGINT NOT NULL, status VARCHAR(20) NOT NULL,
 PRIMARY KEY(order_id,revision,product_id), FOREIGN KEY(order_id,revision) REFERENCES cs_order_revision(order_id,revision));
CREATE INDEX IF NOT EXISTS cs_stock_hold_product ON cs_stock_hold(product_id,status,expires_at);
CREATE TABLE IF NOT EXISTS cs_order_receipt (
 id VARCHAR(36) PRIMARY KEY, order_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, amount NUMERIC(18,2) NOT NULL CHECK(amount>0),
 reference VARCHAR(100) NOT NULL, confirmed_by VARCHAR(36) NOT NULL, confirmed_at BIGINT NOT NULL,
 UNIQUE(entity_id,reference), FOREIGN KEY(order_id,entity_id) REFERENCES cs_commercial_order(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_financing_intent (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, order_id VARCHAR(36) NOT NULL, revision BIGINT NOT NULL,
 amount NUMERIC(18,2) NOT NULL CHECK(amount>0), policy_id VARCHAR(60) NOT NULL, request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL,
 status VARCHAR(30) NOT NULL, created_at BIGINT NOT NULL, UNIQUE(order_id,revision), UNIQUE(entity_id,request_key),
 FOREIGN KEY(order_id,revision) REFERENCES cs_order_revision(order_id,revision));
CREATE TABLE IF NOT EXISTS cs_order_event (
 id VARCHAR(36) PRIMARY KEY, order_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, revision BIGINT NOT NULL,
 from_status VARCHAR(25) NOT NULL, to_status VARCHAR(25) NOT NULL, command_name VARCHAR(30) NOT NULL, reason VARCHAR(100) NOT NULL,
 actor_id VARCHAR(36) NOT NULL, occurred_at BIGINT NOT NULL, FOREIGN KEY(order_id,entity_id) REFERENCES cs_commercial_order(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_data_source (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, supplier_id VARCHAR(36) NOT NULL, display_name VARCHAR(100) NOT NULL,
 nature VARCHAR(30) NOT NULL, permission_ref VARCHAR(100) NOT NULL, valid_from DATE NOT NULL, valid_until DATE NOT NULL, active BOOLEAN NOT NULL,
 FOREIGN KEY(supplier_id,entity_id) REFERENCES cs_supplier(id,entity_id), UNIQUE(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_source_commerce (
 source_id VARCHAR(36) NOT NULL, commerce_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL,
 PRIMARY KEY(source_id,commerce_id), FOREIGN KEY(source_id,entity_id) REFERENCES cs_data_source(id,entity_id),
 FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_import_batch (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, source_id VARCHAR(36) NOT NULL, request_key VARCHAR(80) NOT NULL,
 request_hash VARCHAR(64) NOT NULL, created_at BIGINT NOT NULL, actor_id VARCHAR(36) NOT NULL,
 valid_count INTEGER NOT NULL, incomplete_count INTEGER NOT NULL, rejected_count INTEGER NOT NULL, duplicate_count INTEGER NOT NULL,
 UNIQUE(entity_id,request_key), FOREIGN KEY(source_id,entity_id) REFERENCES cs_data_source(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_import_row (
 batch_id VARCHAR(36) NOT NULL REFERENCES cs_import_batch(id), row_no INTEGER NOT NULL, status VARCHAR(20) NOT NULL,
 issues VARCHAR(500) NOT NULL, payload_json TEXT NOT NULL, PRIMARY KEY(batch_id,row_no));
CREATE TABLE IF NOT EXISTS cs_history_event (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, source_id VARCHAR(36) NOT NULL, commerce_id VARCHAR(36) NOT NULL,
 external_id VARCHAR(80) NOT NULL, event_type VARCHAR(20) NOT NULL, event_date DATE NOT NULL, amount NUMERIC(18,2) NOT NULL,
 currency VARCHAR(3) NOT NULL CHECK(currency='PEN'), original_external_id VARCHAR(80), payload_hash VARCHAR(64) NOT NULL,
 batch_id VARCHAR(36) NOT NULL REFERENCES cs_import_batch(id), UNIQUE(source_id,external_id),
 FOREIGN KEY(source_id,entity_id) REFERENCES cs_data_source(id,entity_id), FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id));
