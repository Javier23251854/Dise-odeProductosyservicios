ALTER TABLE cs_onboarding_session ADD COLUMN identity_screening_required BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE cs_onboarding_session ADD COLUMN identity_screening_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE cs_onboarding_session ADD CONSTRAINT cs_onboarding_screening_attempts_check CHECK (identity_screening_attempts BETWEEN 0 AND 5);
ALTER TABLE cs_onboarding_session DROP CONSTRAINT cs_onboarding_identity_provenance_check;
ALTER TABLE cs_onboarding_session ADD CONSTRAINT cs_onboarding_identity_provenance_check
CHECK (identity_provenance IS NULL OR (status='BIOMETRICS_VERIFIED' AND
((identity_provenance='LAB_SIMULATED' AND identity_screening_required=FALSE) OR
(identity_provenance='LAB_BASIC_SCREENED' AND identity_screening_required=TRUE AND identity_screening_attempts>0))));
