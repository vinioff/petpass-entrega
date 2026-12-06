-- V5: assinatura com valores aplicados, check-in com token em hash e cancelamento, consumos com status e repasse.
-- Backfill da V4 antes de exigir usuário. Tokens QR legados são convertidos para SHA-256.

-- Assinaturas: preço e cota aplicados na contratação (mudar o plano depois não altera contratos antigos)
ALTER TABLE assinaturas
    ADD COLUMN preco_aplicado        NUMERIC(8,2),
    ADD COLUMN vouchers_mes_aplicado SMALLINT;

-- Check-in: datas com fuso, token guardado como hash SHA-256 (64 hex), código como VARCHAR, novo status CANCELADO
ALTER TABLE checkin_sessoes
    ALTER COLUMN token        TYPE VARCHAR(64),
    ALTER COLUMN codigo       TYPE VARCHAR(5),
    ALTER COLUMN expira_em    TYPE TIMESTAMPTZ USING expira_em    AT TIME ZONE 'UTC',
    ALTER COLUMN consumido_em TYPE TIMESTAMPTZ USING consumido_em AT TIME ZONE 'UTC',
    ALTER COLUMN criado_em    TYPE TIMESTAMPTZ USING criado_em    AT TIME ZONE 'UTC';

UPDATE checkin_sessoes
SET token = encode(sha256(convert_to(token, 'UTF8')), 'hex'),
    status = CASE WHEN status = 'PENDENTE' THEN 'EXPIRADO' ELSE status END;

ALTER TABLE checkin_sessoes DROP CONSTRAINT IF EXISTS checkin_sessoes_status_check;
ALTER TABLE checkin_sessoes ADD CONSTRAINT checkin_sessoes_status_check
    CHECK (status IN ('PENDENTE', 'CONSUMIDO', 'EXPIRADO', 'CANCELADO'));
ALTER TABLE checkin_sessoes ADD COLUMN cancelado_em TIMESTAMPTZ;
CREATE INDEX idx_checkin_expira_pendente ON checkin_sessoes (expira_em) WHERE status = 'PENDENTE';

-- Consumos (atendimentos): tutor, status, cancelamento com motivo e repasse como snapshot
ALTER TABLE consumos
    ALTER COLUMN criado_em TYPE TIMESTAMPTZ USING criado_em AT TIME ZONE 'UTC';

ALTER TABLE consumos
    ADD COLUMN usuario_id       UUID        REFERENCES usuarios(id),
    ADD COLUMN status           VARCHAR(10) NOT NULL DEFAULT 'VALIDADO' CHECK (status IN ('VALIDADO', 'CANCELADO')),
    ADD COLUMN valor_repasse    NUMERIC(8,2),          -- snapshot; fica nulo até a equipe definir o repasse por serviço
    ADD COLUMN cancelado_em     TIMESTAMPTZ,
    ADD COLUMN cancelado_por    UUID REFERENCES usuarios(id),
    ADD COLUMN cancelado_motivo VARCHAR(200);

UPDATE consumos c SET usuario_id = a.usuario_id
FROM assinaturas a WHERE a.id = c.assinatura_id;
ALTER TABLE consumos ALTER COLUMN usuario_id SET NOT NULL;

CREATE INDEX idx_consumos_estab_data   ON consumos (estabelecimento_id, criado_em DESC);
CREATE INDEX idx_consumos_usuario_data ON consumos (usuario_id, criado_em DESC);
