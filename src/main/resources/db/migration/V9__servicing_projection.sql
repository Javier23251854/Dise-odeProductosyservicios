-- B09A: authenticated derived positions; these are not additional cash disbursements.
CREATE TABLE IF NOT EXISTS cs_servicing_account (
 id VARCHAR(36) PRIMARY KEY,entity_id VARCHAR(36) NOT NULL,credit_id VARCHAR(36) NOT NULL UNIQUE,
 commerce_id VARCHAR(36) NOT NULL,owner_account VARCHAR(36) NOT NULL,goods_case_id VARCHAR(36) NOT NULL,
 snapshot_json TEXT NOT NULL,snapshot_hash VARCHAR(64) NOT NULL,status VARCHAR(20) NOT NULL,version BIGINT NOT NULL,last_hash VARCHAR(64) NOT NULL,
 UNIQUE(id,entity_id),FOREIGN KEY(credit_id,entity_id) REFERENCES cs_originated_credit(id,entity_id),FOREIGN KEY(goods_case_id,entity_id) REFERENCES cs_goods_case(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_servicing_event (
 id VARCHAR(36) PRIMARY KEY,entity_id VARCHAR(36) NOT NULL,account_id VARCHAR(36) NOT NULL,sequence_no BIGINT NOT NULL,
 kind VARCHAR(30) NOT NULL,payload_json TEXT NOT NULL,request_key VARCHAR(80) NOT NULL,request_hash VARCHAR(64) NOT NULL,
 actor_id VARCHAR(36) NOT NULL,created_at BIGINT NOT NULL,previous_hash VARCHAR(64) NOT NULL,event_hash VARCHAR(64) NOT NULL,
 UNIQUE(account_id,sequence_no),UNIQUE(account_id,request_key),FOREIGN KEY(account_id,entity_id) REFERENCES cs_servicing_account(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_servicing_revision (
 id VARCHAR(36) PRIMARY KEY,entity_id VARCHAR(36) NOT NULL,account_id VARCHAR(36) NOT NULL,sequence_no BIGINT NOT NULL,
 as_of_date DATE NOT NULL,source_hash VARCHAR(64) NOT NULL,content_json TEXT NOT NULL,content_hash VARCHAR(64) NOT NULL,
 actor_id VARCHAR(36) NOT NULL,created_at BIGINT NOT NULL,UNIQUE(account_id,sequence_no),
 FOREIGN KEY(account_id,entity_id) REFERENCES cs_servicing_account(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_servicing_entry (
 id VARCHAR(36) PRIMARY KEY,entity_id VARCHAR(36) NOT NULL,account_id VARCHAR(36) NOT NULL,revision_id VARCHAR(36) NOT NULL REFERENCES cs_servicing_revision(id),
 component VARCHAR(20) NOT NULL CHECK(component IN ('CAPITAL','INTERES','MORA')),delta NUMERIC(18,2) NOT NULL,
 value_date DATE NOT NULL,entry_hash VARCHAR(64) NOT NULL,UNIQUE(revision_id,component),
 FOREIGN KEY(account_id,entity_id) REFERENCES cs_servicing_account(id,entity_id));
CREATE INDEX IF NOT EXISTS cs_servicing_scope ON cs_servicing_account(entity_id,owner_account);
