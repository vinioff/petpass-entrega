-- Status do usuário: o lojista nasce PENDENTE até o credenciamento; o tutor nasce ATIVO.
ALTER TABLE usuarios
    ADD COLUMN status VARCHAR(10) NOT NULL DEFAULT 'ATIVO'
        CHECK (status IN ('ATIVO', 'PENDENTE'));

-- CNPJ (só dígitos) e localização opcional: o cadastro do portal ainda não pede endereço.
ALTER TABLE estabelecimentos ADD COLUMN cnpj VARCHAR(14) UNIQUE;
ALTER TABLE estabelecimentos ALTER COLUMN latitude  DROP NOT NULL;
ALTER TABLE estabelecimentos ALTER COLUMN longitude DROP NOT NULL;
