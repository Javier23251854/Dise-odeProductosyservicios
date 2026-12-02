-- B09B1: authenticated receipt evidence only; no allocation or financial posting.
CREATE TABLE IF NOT EXISTS cs_receipt_stream (
 entity_id VARCHAR(36) PRIMARY KEY REFERENCES cs_entity(id),version BIGINT NOT NULL,last_hash VARCHAR(64) NOT NULL);
CREATE TABLE IF NOT EXISTS cs_receipt_event (
 id VARCHAR(36) PRIMARY KEY,entity_id VARCHAR(36) NOT NULL REFERENCES cs_receipt_stream(entity_id),sequence_no BIGINT NOT NULL,
 kind VARCHAR(30) NOT NULL,bank_ref VARCHAR(80) NOT NULL,servicing_id VARCHAR(36) NOT NULL,payload_json TEXT NOT NULL,
 request_key VARCHAR(80) NOT NULL,request_hash VARCHAR(64) NOT NULL,actor_id VARCHAR(36) NOT NULL,created_at BIGINT NOT NULL,
 previous_hash VARCHAR(64) NOT NULL,event_hash VARCHAR(64) NOT NULL,
 UNIQUE(entity_id,sequence_no),UNIQUE(entity_id,request_key));
CREATE INDEX IF NOT EXISTS cs_receipt_reference ON cs_receipt_event(entity_id,bank_ref,sequence_no);
CREATE INDEX IF NOT EXISTS cs_receipt_account ON cs_receipt_event(entity_id,servicing_id,sequence_no);
