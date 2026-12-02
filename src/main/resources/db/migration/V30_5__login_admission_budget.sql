-- C3-C1: bounded persistent admission, not a public login endpoint.
CREATE TABLE cs_login_admission_gate (
    singleton_id INTEGER PRIMARY KEY CHECK (singleton_id=1),
    last_seen BIGINT NOT NULL CHECK (last_seen>=0)
);
INSERT INTO cs_login_admission_gate(singleton_id,last_seen) VALUES(1,0);
CREATE TABLE cs_login_rate_event (
    event_id VARCHAR(43) PRIMARY KEY,
    scope_name VARCHAR(24) NOT NULL CHECK (scope_name IN ('IP_START','IP_VERIFY','ACCOUNT_EMIT','ACCOUNT_VERIFY')),
    subject_key VARCHAR(64) NOT NULL,
    occurred_at BIGINT NOT NULL CHECK (occurred_at>=0),
    expires_at BIGINT NOT NULL CHECK (expires_at>occurred_at)
);
CREATE INDEX cs_login_rate_subject_idx ON cs_login_rate_event(scope_name,subject_key,occurred_at);
CREATE INDEX cs_login_rate_expiry_idx ON cs_login_rate_event(expires_at);
ALTER TABLE cs_login_challenge ADD COLUMN admission_managed BOOLEAN NOT NULL DEFAULT FALSE;
-- Do not silently admit pre-budget generations.
UPDATE cs_login_challenge SET status='SUPERSEDED',
 terminal_at=CASE WHEN created_at>CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP)*1000 AS BIGINT)
 THEN created_at ELSE CAST(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP)*1000 AS BIGINT) END
WHERE status IN ('PENDING_DELIVERY','READY');
