-- B06: simulation only. Released V1-V5 are not modified.
CREATE TABLE IF NOT EXISTS cs_risk_pool (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL REFERENCES cs_entity(id), reference VARCHAR(100) NOT NULL,
 limit_amount NUMERIC(18,2) NOT NULL CHECK(limit_amount>=0), active BOOLEAN NOT NULL, version BIGINT NOT NULL,
 UNIQUE(id,entity_id), UNIQUE(entity_id,reference));
CREATE TABLE IF NOT EXISTS cs_risk_line (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, pool_id VARCHAR(36) NOT NULL, commerce_id VARCHAR(36) NOT NULL,
 limit_amount NUMERIC(18,2) NOT NULL CHECK(limit_amount>=0), active BOOLEAN NOT NULL, version BIGINT NOT NULL,
 FOREIGN KEY(pool_id,entity_id) REFERENCES cs_risk_pool(id,entity_id), FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id),
 UNIQUE(id,entity_id), UNIQUE(pool_id,commerce_id));
CREATE TABLE IF NOT EXISTS cs_risk_mandate (
 entity_id VARCHAR(36) NOT NULL REFERENCES cs_entity(id), account_id VARCHAR(36) NOT NULL REFERENCES cs_account(id),
 ceiling NUMERIC(18,2) NOT NULL CHECK(ceiling>0), valid_until DATE NOT NULL, evidence_ref VARCHAR(100) NOT NULL,
 PRIMARY KEY(entity_id,account_id));
CREATE TABLE IF NOT EXISTS cs_risk_evaluation (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, commerce_id VARCHAR(36) NOT NULL,
 line_id VARCHAR(36) NOT NULL, intent_id VARCHAR(36) NOT NULL REFERENCES cs_financing_intent(id),
 simulation_id VARCHAR(80) NOT NULL, policy_id VARCHAR(40) NOT NULL CHECK(policy_id='CS-EVAL-SIM-1'),
 mode VARCHAR(20) NOT NULL CHECK(mode='SIMULACION'), request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL,
 snapshot_json TEXT NOT NULL, snapshot_hash VARCHAR(64) NOT NULL, result_json TEXT NOT NULL,
 status VARCHAR(30) NOT NULL CHECK(status IN ('PENDIENTE','APROBADA_SIMULACION','DECLINADA','DEVUELTA')), version BIGINT NOT NULL,
 created_by VARCHAR(36) NOT NULL REFERENCES cs_account(id), created_at BIGINT NOT NULL,
 FOREIGN KEY(commerce_id,entity_id) REFERENCES cs_commerce(id,entity_id), FOREIGN KEY(line_id,entity_id) REFERENCES cs_risk_line(id,entity_id),
 FOREIGN KEY(simulation_id,entity_id) REFERENCES cs_fin_simulation(id,entity_id), UNIQUE(id,entity_id), UNIQUE(entity_id,request_key));
CREATE TABLE IF NOT EXISTS cs_risk_decision (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, evaluation_id VARCHAR(36) NOT NULL UNIQUE,
 decision VARCHAR(30) NOT NULL, reason VARCHAR(100) NOT NULL, request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL,
 actor_id VARCHAR(36) NOT NULL REFERENCES cs_account(id), created_at BIGINT NOT NULL, mandate_json TEXT NOT NULL, decision_snapshot TEXT NOT NULL,
 FOREIGN KEY(evaluation_id,entity_id) REFERENCES cs_risk_evaluation(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_risk_reservation (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, line_id VARCHAR(36) NOT NULL,
 intent_id VARCHAR(36) NOT NULL REFERENCES cs_financing_intent(id), evaluation_id VARCHAR(36) NOT NULL UNIQUE,
 amount NUMERIC(18,2) NOT NULL CHECK(amount>0), expires_at BIGINT NOT NULL,
 status VARCHAR(30) NOT NULL CHECK(status IN ('RESERVADA','EN_ENVIO','INCIERTA','CONSUMIDA','LIBERADA','EXPIRADA')),
 version BIGINT NOT NULL, created_at BIGINT NOT NULL,
 FOREIGN KEY(line_id,entity_id) REFERENCES cs_risk_line(id,entity_id), FOREIGN KEY(evaluation_id,entity_id) REFERENCES cs_risk_evaluation(id,entity_id), UNIQUE(id,entity_id));
CREATE TABLE IF NOT EXISTS cs_risk_reservation_event (
 id VARCHAR(36) PRIMARY KEY, entity_id VARCHAR(36) NOT NULL, reservation_id VARCHAR(36) NOT NULL,
 from_status VARCHAR(30) NOT NULL, to_status VARCHAR(30) NOT NULL, evidence_ref VARCHAR(100) NOT NULL,
 request_key VARCHAR(80) NOT NULL, request_hash VARCHAR(64) NOT NULL, actor_id VARCHAR(36) NOT NULL REFERENCES cs_account(id), created_at BIGINT NOT NULL,
 FOREIGN KEY(reservation_id,entity_id) REFERENCES cs_risk_reservation(id,entity_id), UNIQUE(reservation_id,request_key));
CREATE INDEX IF NOT EXISTS cs_risk_reservation_line_idx ON cs_risk_reservation(line_id,status);
CREATE INDEX IF NOT EXISTS cs_risk_reservation_intent_idx ON cs_risk_reservation(intent_id,status);
CREATE INDEX IF NOT EXISTS cs_risk_evaluation_queue_idx ON cs_risk_evaluation(entity_id,status,created_at);
