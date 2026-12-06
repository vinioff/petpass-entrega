ALTER TABLE usuarios DROP CONSTRAINT usuarios_papel_check;
ALTER TABLE usuarios ADD CONSTRAINT usuarios_papel_check CHECK (papel IN ('TUTOR', 'LOJISTA', 'ADMIN'));
ALTER TABLE usuarios ADD COLUMN uf VARCHAR(2), ADD COLUMN cidade VARCHAR(120),
    ADD COLUMN municipio_ibge INTEGER;

ALTER TABLE estabelecimentos
    ADD COLUMN uf VARCHAR(2),
    ADD COLUMN municipio_ibge INTEGER,
    ADD COLUMN cidade VARCHAR(120),
    ADD COLUMN cep VARCHAR(8),
    ADD COLUMN bairro VARCHAR(120),
    ADD COLUMN descricao VARCHAR(350),
    ADD COLUMN horario VARCHAR(200),
    ADD COLUMN decisao_motivo VARCHAR(300),
    ADD COLUMN decisao_por UUID REFERENCES usuarios(id),
    ADD COLUMN decisao_em TIMESTAMPTZ,
    ADD CONSTRAINT coordenadas_validas CHECK (
        (latitude IS NULL AND longitude IS NULL) OR
        (latitude IS NOT NULL AND longitude IS NOT NULL AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
    );
CREATE INDEX idx_consumos_tutor_mes_validados ON consumos(usuario_id, mes_referencia) WHERE status='VALIDADO';
CREATE INDEX idx_checkin_codigo_historico ON checkin_sessoes(codigo, criado_em DESC);
CREATE UNIQUE INDEX uq_loja_proprietario ON estabelecimentos(proprietario_id) WHERE proprietario_id IS NOT NULL;

-- Instalações que já aplicaram a V5 original podem ter códigos QR V2 ainda em texto.
UPDATE checkin_sessoes
SET token = encode(sha256(convert_to(token, 'UTF8')), 'hex'),
    status = CASE WHEN status = 'PENDENTE' THEN 'EXPIRADO' ELSE status END
WHERE length(token) = 43;
