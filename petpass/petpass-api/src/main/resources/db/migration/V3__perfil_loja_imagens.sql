-- Imagens enviadas pelo portal (logo e capa da loja).
-- Ficam numa tabela à parte para que listar parceiros nunca carregue os bytes do arquivo.
CREATE TABLE imagens (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    content_type  VARCHAR(30) NOT NULL,
    tamanho       INTEGER     NOT NULL,
    conteudo      BYTEA       NOT NULL,
    criado_em     TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE estabelecimentos
    ADD COLUMN logo_imagem_id UUID REFERENCES imagens(id) ON DELETE SET NULL,
    ADD COLUMN capa_imagem_id UUID REFERENCES imagens(id) ON DELETE SET NULL;
