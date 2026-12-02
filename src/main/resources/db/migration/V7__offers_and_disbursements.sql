-- Synthetic origination only. Prior migrations are immutable.
CREATE TABLE IF NOT EXISTS cs_credit_offer (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, evaluation_id VARCHAR(36) NOT NULL,
 reservation_id VARCHAR(36) NOT NULL UNIQUE, commerce_id VARCHAR(36) NOT NULL,
 contract_json TEXT NOT NULL, contract_hash VARCHAR(64) NOT NULL, expires_at BIGINT NOT NULL,
 status VARCHAR(30) NOT NULL CHECK(status IN ('OFERTADA','ACEPTADA','CANCELADA')), version BIGINT NOT NULL,
 request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL, created_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 UNIQUE(id,entity_id), UNIQUE(entity_id,request_key),
 FOREIGN KEY(evaluation_id,entity_id) REFERENCES cs_risk_evaluation(id,entity_id),
 FOREIGN KEY(reservation_id,entity_id) REFERENCES cs_risk_reservation(id,entity_id),
 FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_credit_acceptance (
 offer_id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, actor_id VARCHAR(36) NOT NULL,
 contract_hash VARCHAR(64) NOT NULL, accepted_at BIGINT NOT NULL, request_key VARCHAR(80) NOT NULL,
 request_hash VARCHAR(64) NOT NULL, declaration TEXT NOT NULL,
 FOREIGN KEY(offer_id,entity_id) REFERENCES cs_credit_offer(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_credit_counter (
 entity_id VARCHAR(36) PRIMARY KEY REFERENCES cs_entity(id), next_number BIGINT NOT NULL CHECK(next_number>0));
CREATE TABLE IF NOT EXISTS cs_originated_credit (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, offer_id VARCHAR(36) NOT NULL UNIQUE,
 credit_number VARCHAR(60) NOT NULL, status VARCHAR(40) NOT NULL CHECK(status IN ('PENDIENTE_DESEMBOLSO','ACTIVO_SIMULACION','FALLIDO','CANCELADO')),
 principal NUMERIC(18,2) NOT NULL CHECK(principal>0), currency VARCHAR(3) NOT NULL CHECK(currency='PEN'),
 effective_date DATE, created_at BIGINT NOT NULL, UNIQUE(entity_id,credit_number), UNIQUE(id,entity_id),
 FOREIGN KEY(offer_id,entity_id) REFERENCES cs_credit_offer(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_credit_authorization (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, offer_id VARCHAR(36) NOT NULL UNIQUE,
 payload_json TEXT NOT NULL, payload_hash VARCHAR(64) NOT NULL, actor_id VARCHAR(36) NOT NULL,
 mandate_json TEXT NOT NULL, expires_at BIGINT NOT NULL, request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL,
 created_at BIGINT NOT NULL, UNIQUE(id,entity_id),
 FOREIGN KEY(offer_id,entity_id) REFERENCES cs_credit_offer(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_payment_outbox (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, authorization_id VARCHAR(36) NOT NULL UNIQUE,
 offer_id VARCHAR(36) NOT NULL UNIQUE, instruction_key VARCHAR(36) NOT NULL UNIQUE,
 status VARCHAR(30) NOT NULL CHECK(status IN ('LISTO','EN_PROCESO','INCIERTO','CONFIRMADO','RECHAZADO','DISCREPANCIA','CANCELADO')),
 attempts INT NOT NULL, lease_until BIGINT NOT NULL, external_ref VARCHAR(60), last_error VARCHAR(120), version BIGINT NOT NULL,
 FOREIGN KEY(authorization_id,entity_id) REFERENCES cs_credit_authorization(id,entity_id),
 FOREIGN KEY(offer_id,entity_id) REFERENCES cs_credit_offer(id,entity_id));
-- Independent durable state of the simulated bank, never an operational banking connection.
CREATE TABLE IF NOT EXISTS cs_sim_bank_operation (
 instruction_key VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL,
 payload_json TEXT NOT NULL, payload_hash VARCHAR(64) NOT NULL, external_ref VARCHAR(60) NOT NULL UNIQUE,
 status VARCHAR(20) NOT NULL CHECK(status IN ('PENDIENTE','CONFIRMADO','RECHAZADO')), version BIGINT NOT NULL);
CREATE TABLE IF NOT EXISTS cs_payment_inbox (
 event_id VARCHAR(80) NOT NULL, entity_id VARCHAR(36) NOT NULL, outbox_id VARCHAR(36) NOT NULL REFERENCES cs_payment_outbox(id),
 receipt_json TEXT NOT NULL, receipt_hash VARCHAR(64) NOT NULL, received_at BIGINT NOT NULL,
 PRIMARY KEY(entity_id,event_id));
CREATE TABLE IF NOT EXISTS cs_credit_entry (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, credit_id VARCHAR(36) NOT NULL UNIQUE,
 outbox_id VARCHAR(36) NOT NULL UNIQUE REFERENCES cs_payment_outbox(id),
 component VARCHAR(20) NOT NULL CHECK(component='CAPITAL'), amount NUMERIC(18,2) NOT NULL CHECK(amount>0),
 value_date DATE NOT NULL, external_ref VARCHAR(60) NOT NULL, entry_hash VARCHAR(64) NOT NULL,
 FOREIGN KEY(credit_id,entity_id) REFERENCES cs_originated_credit(id,entity_id));
CREATE INDEX IF NOT EXISTS cs_payment_outbox_queue_idx ON cs_payment_outbox(entity_id,status);
