-- Append-only servicing evidence. Previous migrations are unchanged.
CREATE TABLE IF NOT EXISTS cs_goods_case (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, credit_id VARCHAR(36) NOT NULL UNIQUE,
 commerce_id VARCHAR(36) NOT NULL, supplier_id VARCHAR(36) NOT NULL, order_id VARCHAR(36) NOT NULL,
 snapshot_json TEXT NOT NULL, snapshot_hash VARCHAR(64) NOT NULL, status VARCHAR(40) NOT NULL,
 version BIGINT NOT NULL, last_hash VARCHAR(64) NOT NULL,
 UNIQUE(id,entity_id), FOREIGN KEY(credit_id,entity_id) REFERENCES cs_originated_credit(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_goods_event (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, case_id VARCHAR(36) NOT NULL,
 sequence_no BIGINT NOT NULL, kind VARCHAR(40) NOT NULL, line_no INT NOT NULL, quantity NUMERIC(18,3) NOT NULL,
 evidence_ref VARCHAR(100) NOT NULL, payload_json TEXT NOT NULL, request_key VARCHAR(80) NOT NULL,
 request_hash VARCHAR(64) NOT NULL, actor_id VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 previous_hash VARCHAR(64) NOT NULL, event_hash VARCHAR(64) NOT NULL,
 UNIQUE(case_id,sequence_no), UNIQUE(case_id,request_key), FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_goods_dispute (
 id VARCHAR(36) PRIMARY KEY, case_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, line_no INT NOT NULL,
 amount NUMERIC(18,2) NOT NULL CHECK(amount>0), reason VARCHAR(100) NOT NULL, responsible_party VARCHAR(30) NOT NULL,
 created_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL, status VARCHAR(20) NOT NULL,
 record_hash VARCHAR(64) NOT NULL, FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_goods_note (
 id VARCHAR(36) PRIMARY KEY, case_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, dispute_id VARCHAR(36) NOT NULL REFERENCES cs_goods_dispute(id),
 amount NUMERIC(18,2) NOT NULL CHECK(amount>0), reference VARCHAR(100) NOT NULL, actor_id VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 record_hash VARCHAR(64) NOT NULL, UNIQUE(entity_id,reference), FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_goods_refund (
 id VARCHAR(36) PRIMARY KEY, case_id VARCHAR(36) NOT NULL, entity_id VARCHAR(36) NOT NULL, note_id VARCHAR(36) NOT NULL REFERENCES cs_goods_note(id),
 dispute_id VARCHAR(36) NOT NULL REFERENCES cs_goods_dispute(id), amount NUMERIC(18,2) NOT NULL CHECK(amount>0),
 payload_json TEXT NOT NULL, payload_hash VARCHAR(64) NOT NULL, authorized_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 status VARCHAR(25) NOT NULL, attempts INT NOT NULL, lease_until BIGINT NOT NULL, external_ref VARCHAR(60), record_hash VARCHAR(64) NOT NULL,
 UNIQUE(id,entity_id), FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_sim_goods_refund (
 refund_key VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, original_key VARCHAR(36) NOT NULL REFERENCES cs_sim_bank_operation(instruction_key),
 payload_json TEXT NOT NULL, payload_hash VARCHAR(64) NOT NULL, external_ref VARCHAR(60) NOT NULL UNIQUE,
 status VARCHAR(20) NOT NULL CHECK(status IN ('PENDIENTE','CONFIRMADO','RECHAZADO')), version BIGINT NOT NULL);
CREATE TABLE IF NOT EXISTS cs_goods_inbox (
 event_id VARCHAR(80) NOT NULL, entity_id VARCHAR(36) NOT NULL, case_id VARCHAR(36) NOT NULL,
 refund_id VARCHAR(36) NOT NULL, receipt_json TEXT NOT NULL, receipt_hash VARCHAR(64) NOT NULL,
 PRIMARY KEY(entity_id,event_id), FOREIGN KEY(refund_id,entity_id) REFERENCES cs_goods_refund(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_goods_proposal (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, case_id VARCHAR(36) NOT NULL,
 dispute_id VARCHAR(36) NOT NULL REFERENCES cs_goods_dispute(id), kind VARCHAR(20) NOT NULL,
 source_id VARCHAR(36), amount NUMERIC(18,2) NOT NULL CHECK(amount>0), reason VARCHAR(100) NOT NULL,
 content_json TEXT NOT NULL, content_hash VARCHAR(64) NOT NULL, created_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL,
 status VARCHAR(20) NOT NULL, accepted_by VARCHAR(36), accepted_at BIGINT,
 FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_credit_adjustment (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, case_id VARCHAR(36) NOT NULL,
 credit_id VARCHAR(36) NOT NULL, proposal_id VARCHAR(36) NOT NULL UNIQUE REFERENCES cs_goods_proposal(id),
 dispute_id VARCHAR(36) NOT NULL REFERENCES cs_goods_dispute(id), source_kind VARCHAR(20) NOT NULL, source_id VARCHAR(36) NOT NULL,
 delta NUMERIC(18,2) NOT NULL CHECK(delta<>0), value_date DATE NOT NULL, reversal_of VARCHAR(36) REFERENCES cs_credit_adjustment(id),
 created_by VARCHAR(36) NOT NULL, created_at BIGINT NOT NULL, entry_hash VARCHAR(64) NOT NULL,
 FOREIGN KEY(case_id,entity_id) REFERENCES cs_goods_case(id,entity_id), FOREIGN KEY(credit_id,entity_id) REFERENCES cs_originated_credit(id,entity_id));
CREATE INDEX IF NOT EXISTS cs_goods_case_scope ON cs_goods_case(entity_id,commerce_id,supplier_id);
CREATE INDEX IF NOT EXISTS cs_credit_adjustment_credit ON cs_credit_adjustment(credit_id);
CREATE INDEX IF NOT EXISTS cs_goods_refund_queue ON cs_goods_refund(entity_id,status);
