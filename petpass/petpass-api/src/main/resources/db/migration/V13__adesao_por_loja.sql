ALTER TABLE assinaturas
    ADD COLUMN unidade_adesao_id UUID REFERENCES estabelecimentos(id),
    DROP CONSTRAINT assinaturas_status_check,
    ADD CONSTRAINT assinaturas_status_check CHECK (
        (unidade_adesao_id IS NULL AND status IN ('AGUARDANDO_PAGAMENTO','ATIVA','INADIMPLENTE','CANCELADA'))
        OR (unidade_adesao_id IS NOT NULL AND status IN ('AGUARDANDO_ATIVACAO','ATIVA','CANCELADA')
            AND preco_aplicado IS NULL AND proxima_renovacao IS NULL)
    );

CREATE INDEX idx_assinaturas_unidade_adesao ON assinaturas(unidade_adesao_id, criado_em DESC, id)
    WHERE unidade_adesao_id IS NOT NULL;
