-- B10: Identity and Offline Sync

CREATE TABLE IF NOT EXISTS cs_identity_verification (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  account_id     VARCHAR(36) NOT NULL,
  provider       VARCHAR(50) NOT NULL,
  provider_ref   VARCHAR(100) NOT NULL,
  status         VARCHAR(20) NOT NULL CHECK(status IN ('PENDING', 'PASSED', 'FAILED')),
  evidence_json  TEXT NOT NULL,
  verification_hash VARCHAR(64) NOT NULL,
  actor_id       VARCHAR(36) NOT NULL,
  created_at     BIGINT NOT NULL,
  UNIQUE(account_id, provider_ref),
  FOREIGN KEY(account_id) REFERENCES cs_account(id), FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE TABLE IF NOT EXISTS cs_offline_draft (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  actor_id       VARCHAR(36) NOT NULL,
  action_type    VARCHAR(50) NOT NULL,
  payload_json   TEXT NOT NULL,
  client_timestamp BIGINT NOT NULL,
  status         VARCHAR(20) NOT NULL CHECK(status IN ('PENDING', 'PROCESSED', 'DISCARDED')),
  server_timestamp BIGINT NOT NULL,
  FOREIGN KEY(actor_id) REFERENCES cs_account(id), FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE INDEX IF NOT EXISTS cs_identity_account ON cs_identity_verification(account_id);
CREATE INDEX IF NOT EXISTS cs_offline_actor ON cs_offline_draft(actor_id, status);
