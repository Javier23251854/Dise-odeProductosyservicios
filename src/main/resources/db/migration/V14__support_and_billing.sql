-- B11: Support, Reporting and SaaS Billing

CREATE TABLE IF NOT EXISTS cs_support_ticket (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  account_id     VARCHAR(36) NOT NULL,
  ticket_type    VARCHAR(20) NOT NULL CHECK(ticket_type IN ('CLAIM', 'RECTIFICATION', 'CERTIFICATE', 'INQUIRY')),
  status         VARCHAR(20) NOT NULL CHECK(status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
  subject        VARCHAR(200) NOT NULL,
  resolution     TEXT,
  actor_id       VARCHAR(36) NOT NULL,
  created_at     BIGINT NOT NULL,
  updated_at     BIGINT NOT NULL,
  FOREIGN KEY(account_id) REFERENCES cs_account(id),
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE TABLE IF NOT EXISTS cs_billing_event (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  event_type     VARCHAR(50) NOT NULL,
  unit_price     NUMERIC(18,4) NOT NULL,
  quantity       NUMERIC(18,4) NOT NULL,
  total_amount   NUMERIC(18,4) NOT NULL,
  billed_month   VARCHAR(7) NOT NULL, -- Format YYYY-MM
  status         VARCHAR(20) NOT NULL CHECK(status IN ('UNBILLED', 'BILLED', 'PAID', 'DISPUTED')),
  created_at     BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE INDEX IF NOT EXISTS cs_ticket_account ON cs_support_ticket(account_id);
CREATE INDEX IF NOT EXISTS cs_billing_entity_month ON cs_billing_event(entity_id, billed_month);
