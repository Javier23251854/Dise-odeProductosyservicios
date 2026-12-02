-- B09B2: Payment Reversals
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS reversed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS reversed_at BIGINT;
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS reverse_reason VARCHAR(300);
