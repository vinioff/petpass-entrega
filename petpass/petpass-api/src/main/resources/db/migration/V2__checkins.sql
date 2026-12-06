-- Fluxo: lojista gera a sessão (QR) -> tutor resgata no app. Ver "Decisão Técnica: Check-in" no checkpoint.
CREATE TABLE checkin_sessoes (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    estabelecimento_id  UUID        NOT NULL REFERENCES estabelecimentos(id),
    servico_codigo      VARCHAR(30) NOT NULL REFERENCES servicos(codigo),
    token               CHAR(43)    NOT NULL UNIQUE,   -- 32 bytes aleatórios em base64url (vai no QR)
    codigo              CHAR(5)     NOT NULL,          -- contingência: digitação manual
    expira_em           TIMESTAMP   NOT NULL,
    status              VARCHAR(10) NOT NULL DEFAULT 'PENDENTE'
                        CHECK (status IN ('PENDENTE', 'CONSUMIDO', 'EXPIRADO')),
    usuario_id          UUID REFERENCES usuarios(id),  -- preenchido no resgate
    consumido_em        TIMESTAMP,
    criado_em           TIMESTAMP   NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_checkin_codigo_pendente ON checkin_sessoes (codigo) WHERE status = 'PENDENTE';

CREATE TABLE consumos (                               -- base da cota mensal e do relatório financeiro
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    checkin_id          UUID        NOT NULL UNIQUE REFERENCES checkin_sessoes(id),
    assinatura_id       UUID        NOT NULL REFERENCES assinaturas(id),
    estabelecimento_id  UUID        NOT NULL REFERENCES estabelecimentos(id),
    servico_codigo      VARCHAR(30) NOT NULL REFERENCES servicos(codigo),
    mes_referencia      DATE        NOT NULL,
    criado_em           TIMESTAMP   NOT NULL DEFAULT now()
);
CREATE INDEX idx_consumos_assinatura_mes ON consumos (assinatura_id, mes_referencia);
