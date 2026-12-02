-- B09B2: Payment Corrections (R05)
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS original_value_date DATE;
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS corrected_at BIGINT;
ALTER TABLE cs_payment_application ADD COLUMN IF NOT EXISTS correction_reason VARCHAR(300);
