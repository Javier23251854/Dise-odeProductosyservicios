-- B11/R09: Attention, Collection, Reports, and Tracking

ALTER TABLE cs_support_ticket ADD COLUMN credit_id VARCHAR(36);
ALTER TABLE cs_support_ticket ADD COLUMN assignee_id VARCHAR(36);
ALTER TABLE cs_support_ticket ADD COLUMN due_date BIGINT DEFAULT 0;
ALTER TABLE cs_support_ticket ADD COLUMN evidence_json TEXT;
ALTER TABLE cs_support_ticket ADD COLUMN contact_channel VARCHAR(100);

CREATE TABLE cs_collection_notice (
    id VARCHAR(36) PRIMARY KEY,
    entity_id VARCHAR(36) NOT NULL,
    credit_id VARCHAR(36) NOT NULL,
    ticket_id VARCHAR(36),
    status VARCHAR(20) NOT NULL CHECK (status IN ('SIMULADO', 'ENVIADO', 'ENTREGADO', 'INVALIDADO')),
    amount_due NUMERIC(18,2) NOT NULL,
    created_at BIGINT NOT NULL,
    sent_at BIGINT,
    FOREIGN KEY(entity_id) REFERENCES cs_entity(id),
    FOREIGN KEY(ticket_id) REFERENCES cs_support_ticket(id)
);

CREATE TABLE cs_portfolio_cohort (
    id VARCHAR(36) PRIMARY KEY,
    entity_id VARCHAR(36) NOT NULL,
    name VARCHAR(100) NOT NULL,
    observation_window_start BIGINT NOT NULL,
    observation_window_end BIGINT NOT NULL,
    quality_score NUMERIC(5,2),
    created_at BIGINT NOT NULL,
    FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

CREATE TABLE cs_tracking_alert (
    id VARCHAR(36) PRIMARY KEY,
    entity_id VARCHAR(36) NOT NULL,
    cohort_id VARCHAR(36) NOT NULL,
    recipient_role VARCHAR(50) NOT NULL,
    message TEXT NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ACKNOWLEDGED')),
    created_at BIGINT NOT NULL,
    FOREIGN KEY(entity_id) REFERENCES cs_entity(id),
    FOREIGN KEY(cohort_id) REFERENCES cs_portfolio_cohort(id)
);
