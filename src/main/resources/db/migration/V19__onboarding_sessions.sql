-- B10/R07: Onboarding Sessions
CREATE TABLE cs_onboarding_session (
    id VARCHAR(36) PRIMARY KEY,
    entity_id VARCHAR(36) NOT NULL,
    email VARCHAR(150) NOT NULL,
    secret_key VARCHAR(100) NOT NULL,
    commerce_name VARCHAR(150),
    dni VARCHAR(100),
    name VARCHAR(200),
    dob VARCHAR(100),
    address VARCHAR(300),
    otp_hash VARCHAR(150),
    otp_attempts INT DEFAULT 0,
    status VARCHAR(50) NOT NULL,
    created_at BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    consumed_at BIGINT
);

CREATE INDEX idx_cs_onboarding_email ON cs_onboarding_session(email);
