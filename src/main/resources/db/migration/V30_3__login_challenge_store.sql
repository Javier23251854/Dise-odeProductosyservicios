-- Internal C2 infrastructure only. No public login route uses this table yet.
CREATE TABLE cs_login_challenge (
    id VARCHAR(43) PRIMARY KEY,
    account_id VARCHAR(36) NOT NULL,
    entity_id VARCHAR(36) NOT NULL,
    purpose VARCHAR(20) NOT NULL CHECK (purpose = 'LOGIN_EMAIL'),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING_DELIVERY','READY','CONSUMED','DELIVERY_FAILED','EXPIRED','SUPERSEDED','EXHAUSTED')),
    key_version VARCHAR(40) NOT NULL,
    otp_mac VARCHAR(64) NOT NULL,
    created_at BIGINT NOT NULL CHECK (created_at >= 0),
    expires_at BIGINT NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 3),
    terminal_at BIGINT,
    CONSTRAINT cs_login_challenge_membership_fk FOREIGN KEY(account_id,entity_id) REFERENCES cs_membership(account_id,entity_id),
    CONSTRAINT cs_login_challenge_time_ck CHECK (expires_at > created_at AND (terminal_at IS NULL OR terminal_at >= created_at)),
    CONSTRAINT cs_login_challenge_terminal_ck CHECK (
        (status IN ('PENDING_DELIVERY','READY') AND terminal_at IS NULL)
        OR (status IN ('CONSUMED','DELIVERY_FAILED','EXPIRED','SUPERSEDED','EXHAUSTED') AND terminal_at IS NOT NULL)),
    CONSTRAINT cs_login_challenge_attempt_ck CHECK (
        (status = 'PENDING_DELIVERY' AND attempts = 0)
        OR (status = 'READY' AND attempts < 3)
        OR (status = 'EXHAUSTED' AND attempts = 3)
        OR (status = 'CONSUMED' AND attempts BETWEEN 1 AND 3)
        OR (status IN ('DELIVERY_FAILED','EXPIRED','SUPERSEDED')))
);
CREATE INDEX cs_login_challenge_account_idx ON cs_login_challenge(account_id,purpose,created_at);
CREATE INDEX cs_login_challenge_expiry_idx ON cs_login_challenge(status,expires_at);
