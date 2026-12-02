-- B02.04: Máquinas de estado completas para IDENTIDAD, DISPUTA, REINTEGRO, RESERVA y POLITICA

-- Ampliar IDENTIDAD: estados completos según DICCIONARIO_ESTADOS.md
ALTER TABLE cs_identity_verification
    DROP CONSTRAINT IF EXISTS cs_identity_verification_status_check;
ALTER TABLE cs_identity_verification
    ADD CONSTRAINT cs_identity_verification_status_check
    CHECK(status IN ('PENDIENTE','EN_REVISION','OBSERVADA','VERIFICADA','REVERIFICACION_REQUERIDA'));

-- Actualizar filas existentes al nuevo vocabulario
UPDATE cs_identity_verification SET status = 'VERIFICADA'    WHERE status = 'PASSED';
UPDATE cs_identity_verification SET status = 'OBSERVADA'     WHERE status = 'FAILED';
UPDATE cs_identity_verification SET status = 'PENDIENTE'     WHERE status = 'PENDING';

-- DISPUTA (nace de cs_support_ticket CLAIM → máquina propia)
CREATE TABLE IF NOT EXISTS cs_dispute (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  ticket_id      VARCHAR(36) NOT NULL REFERENCES cs_support_ticket(id),
  account_id     VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  status         VARCHAR(30) NOT NULL CHECK(status IN ('ABIERTA','EN_INVESTIGACION','RESUELTA','CERRADA')),
  actor_id       VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  opened_at      BIGINT NOT NULL,
  resolved_at    BIGINT,
  resolution     TEXT,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

-- REINTEGRO
CREATE TABLE IF NOT EXISTS cs_reintegro (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  dispute_id     VARCHAR(36) REFERENCES cs_dispute(id),
  account_id     VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  amount         NUMERIC(18,4) NOT NULL,
  status         VARCHAR(30) NOT NULL CHECK(status IN ('SOLICITADO','AUTORIZADO','ENVIADO','RESULTADO_DESCONOCIDO','CONFIRMADO','RECHAZADO')),
  actor_id       VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  created_at     BIGINT NOT NULL,
  updated_at     BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

-- RESERVA (exposición crediticia antes del desembolso)
CREATE TABLE IF NOT EXISTS cs_reserva (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  account_id     VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  amount         NUMERIC(18,4) NOT NULL,
  status         VARCHAR(20) NOT NULL CHECK(status IN ('ACTIVA','CONSUMIDA','LIBERADA','EXPIRADA')),
  expires_at     BIGINT NOT NULL,
  actor_id       VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  created_at     BIGINT NOT NULL,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id)
);

-- POLITICA (versionado del catálogo de reglas)
CREATE TABLE IF NOT EXISTS cs_politica_version (
  id             VARCHAR(36) PRIMARY KEY,
  entity_id      VARCHAR(36) NOT NULL,
  version_tag    VARCHAR(30) NOT NULL,
  status         VARCHAR(20) NOT NULL CHECK(status IN ('BORRADOR','EN_REVISION','APROBADA','RETIRADA')),
  policy_json    TEXT NOT NULL,
  policy_hash    VARCHAR(64) NOT NULL,
  actor_id       VARCHAR(36) NOT NULL REFERENCES cs_account(id),
  created_at     BIGINT NOT NULL,
  approved_at    BIGINT,
  FOREIGN KEY(entity_id) REFERENCES cs_entity(id),
  UNIQUE(entity_id, version_tag)
);

CREATE INDEX IF NOT EXISTS cs_dispute_ticket   ON cs_dispute(ticket_id);
CREATE INDEX IF NOT EXISTS cs_reintegro_acct   ON cs_reintegro(account_id);
CREATE INDEX IF NOT EXISTS cs_reserva_acct     ON cs_reserva(account_id, status);
CREATE INDEX IF NOT EXISTS cs_politica_entity  ON cs_politica_version(entity_id, status);
