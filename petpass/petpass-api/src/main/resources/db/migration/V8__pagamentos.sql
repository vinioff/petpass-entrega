ALTER TABLE assinaturas DROP CONSTRAINT assinaturas_status_check,
    ALTER COLUMN status TYPE VARCHAR(24),
    ADD COLUMN proxima_renovacao DATE;
ALTER TABLE assinaturas ADD CONSTRAINT assinaturas_status_check CHECK
    (status IN ('AGUARDANDO_PAGAMENTO','ATIVA','INADIMPLENTE','CANCELADA'));
DROP INDEX uq_assinatura_ativa;
CREATE UNIQUE INDEX uq_assinatura_aberta ON assinaturas(usuario_id) WHERE status <> 'CANCELADA';
-- Contratos anteriores continuam ativos. O primeiro ciclo novo começa no próximo aniversário mensal.
UPDATE assinaturas SET proxima_renovacao = (
    SELECT min(d::date) FROM generate_series(date_trunc('month',current_date),
            date_trunc('month',current_date) + interval '1 month', interval '1 month') m
    CROSS JOIN LATERAL (SELECT least(m + (extract(day from inicio)::int-1)*interval '1 day',
           m + interval '1 month - 1 day') AS d) ciclo WHERE d::date > current_date
) WHERE status <> 'CANCELADA';
CREATE TABLE pagamentos (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assinatura_id uuid NOT NULL REFERENCES assinaturas(id),
    valor numeric(8,2) NOT NULL CHECK (valor >= 0),
    status varchar(10) NOT NULL DEFAULT 'PENDENTE' CHECK (status IN ('PENDENTE','PAGA','VENCIDA')),
    referencia date NOT NULL, vencimento date NOT NULL, pago_em timestamptz,
    id_externo uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    UNIQUE (assinatura_id,referencia)
);
