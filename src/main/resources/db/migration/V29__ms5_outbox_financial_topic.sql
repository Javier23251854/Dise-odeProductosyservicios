-- V29: Add financial.position.v1 topic to cs_ms4_outbox check constraint.
-- Additive migration for MS5-B; V1-V28 remain completely unchanged.

ALTER TABLE cs_ms4_outbox DROP CONSTRAINT IF EXISTS "CONSTRAINT_F98";
ALTER TABLE cs_ms4_outbox DROP CONSTRAINT IF EXISTS cs_ms4_outbox_topic_check;
ALTER TABLE cs_ms4_outbox ADD CONSTRAINT cs_ms4_outbox_topic_check
  CHECK(topic IN ('commercial.suppliers.v1','reporting.portfolio.v1','financial.position.v1'));
