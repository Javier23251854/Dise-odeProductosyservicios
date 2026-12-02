-- B09B2: payment application and allocation
CREATE TABLE IF NOT EXISTS cs_payment_application (
  id           VARCHAR(36) PRIMARY KEY,
  entity_id    VARCHAR(36) NOT NULL,
  account_id   VARCHAR(36) NOT NULL,
  receipt_ref  VARCHAR(80) NOT NULL,
  receipt_hash VARCHAR(64) NOT NULL,
  amount       NUMERIC(18,2) NOT NULL,
  applied      NUMERIC(18,2) NOT NULL,
  remainder    NUMERIC(18,2) NOT NULL,
  value_date   DATE NOT NULL,
  third_party  BOOLEAN NOT NULL DEFAULT FALSE,
  choice       VARCHAR(20) NOT NULL DEFAULT 'NORMAL'
                 CHECK(choice IN ('NORMAL','PREPAGO_CUOTA','PREPAGO_PLAZO','ADELANTO')),
  request_key  VARCHAR(80) NOT NULL,
  request_hash VARCHAR(64) NOT NULL,
  actor_id     VARCHAR(36) NOT NULL,
  created_at   BIGINT NOT NULL,
  UNIQUE(account_id, request_key),
  FOREIGN KEY(account_id, entity_id) REFERENCES cs_servicing_account(id, entity_id)
);

CREATE TABLE IF NOT EXISTS cs_payment_allocation (
  id              VARCHAR(36) PRIMARY KEY,
  entity_id       VARCHAR(36) NOT NULL,
  application_id  VARCHAR(36) NOT NULL REFERENCES cs_payment_application(id),
  component       VARCHAR(20) NOT NULL CHECK(component IN ('MORA','INTERES','CAPITAL')),
  installment_no  INT,
  amount          NUMERIC(18,2) NOT NULL,
  value_date      DATE NOT NULL,
  entry_hash      VARCHAR(64) NOT NULL
);

-- B09C: updated schedule after prepayment
CREATE TABLE IF NOT EXISTS cs_schedule_version (
  id           VARCHAR(36) PRIMARY KEY,
  entity_id    VARCHAR(36) NOT NULL,
  account_id   VARCHAR(36) NOT NULL,
  version_no   INT NOT NULL,
  trigger_id   VARCHAR(36) NOT NULL,
  schedule_json TEXT NOT NULL,
  schedule_hash VARCHAR(64) NOT NULL,
  tcea         NUMERIC(18,12),
  actor_id     VARCHAR(36) NOT NULL,
  created_at   BIGINT NOT NULL,
  UNIQUE(account_id, version_no),
  FOREIGN KEY(account_id, entity_id) REFERENCES cs_servicing_account(id, entity_id)
);

-- B09C: closure evidence
CREATE TABLE IF NOT EXISTS cs_credit_closure (
  id           VARCHAR(36) PRIMARY KEY,
  entity_id    VARCHAR(36) NOT NULL,
  account_id   VARCHAR(36) NOT NULL UNIQUE,
  credit_id    VARCHAR(36) NOT NULL,
  closure_type VARCHAR(20) NOT NULL CHECK(closure_type IN ('CANCELACION','REGULARIZACION')),
  evidence_json TEXT NOT NULL,
  evidence_hash VARCHAR(64) NOT NULL,
  actor_id     VARCHAR(36) NOT NULL,
  created_at   BIGINT NOT NULL,
  FOREIGN KEY(account_id, entity_id) REFERENCES cs_servicing_account(id, entity_id),
  FOREIGN KEY(credit_id, entity_id) REFERENCES cs_originated_credit(id, entity_id)
);

CREATE INDEX IF NOT EXISTS cs_payment_app_scope ON cs_payment_application(entity_id, account_id);
CREATE INDEX IF NOT EXISTS cs_payment_alloc_app ON cs_payment_allocation(application_id);
CREATE INDEX IF NOT EXISTS cs_schedule_ver_scope ON cs_schedule_version(entity_id, account_id);
