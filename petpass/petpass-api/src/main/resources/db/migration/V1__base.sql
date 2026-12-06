CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE usuarios (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auth_uid        VARCHAR(128) NOT NULL UNIQUE,      -- uid do provedor de identidade (Firebase Auth ou subject do JWT)
    nome            VARCHAR(120) NOT NULL,
    email           VARCHAR(160) NOT NULL UNIQUE,
    telefone        VARCHAR(20),
    foto_path       VARCHAR(255),                      -- caminho da foto no storage; o arquivo NÃO fica no Postgres
    papel           VARCHAR(10)  NOT NULL CHECK (papel IN ('TUTOR', 'LOJISTA')),
    lgpd_aceite_em  TIMESTAMP,                         -- registro do consentimento (LGPD)
    criado_em       TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE pets (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id  UUID         NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    nome        VARCHAR(80)  NOT NULL,
    especie     VARCHAR(20)  NOT NULL,
    raca        VARCHAR(60),
    nascimento  DATE,
    criado_em   TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE estabelecimentos (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    proprietario_id  UUID REFERENCES usuarios(id),     -- lojista dono do cadastro
    nome             VARCHAR(160) NOT NULL,
    categoria        VARCHAR(20)  NOT NULL
                     CHECK (categoria IN ('PET_SHOP', 'CLINICA', 'BANHO_E_TOSA', 'HOTEL_PET')),
    endereco         VARCHAR(255),
    telefone         VARCHAR(20),
    latitude         DOUBLE PRECISION NOT NULL,
    longitude        DOUBLE PRECISION NOT NULL,
    ativo            BOOLEAN      NOT NULL DEFAULT true,
    criado_em        TIMESTAMP    NOT NULL DEFAULT now(),
    -- coluna calculada para busca por raio (PostGIS); a entidade JPA não precisa mapeá-la
    geog GEOGRAPHY(Point, 4326) GENERATED ALWAYS AS
         (CAST(ST_SetSRID(ST_MakePoint(longitude, latitude), 4326) AS geography)) STORED
);
CREATE INDEX idx_estabelecimentos_geog ON estabelecimentos USING GIST (geog);

CREATE TABLE planos (
    codigo         VARCHAR(20) PRIMARY KEY,
    nome           VARCHAR(40)   NOT NULL,
    preco_mensal   NUMERIC(8,2)  NOT NULL,
    vouchers_mes   SMALLINT      NOT NULL,
    desconto_pct   SMALLINT      NOT NULL
);

CREATE TABLE servicos (
    codigo  VARCHAR(30) PRIMARY KEY,
    nome    VARCHAR(60) NOT NULL
);

CREATE TABLE plano_servicos (
    plano_codigo    VARCHAR(20) NOT NULL REFERENCES planos(codigo),
    servico_codigo  VARCHAR(30) NOT NULL REFERENCES servicos(codigo),
    PRIMARY KEY (plano_codigo, servico_codigo)
);

CREATE TABLE assinaturas (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id    UUID        NOT NULL REFERENCES usuarios(id),
    plano_codigo  VARCHAR(20) NOT NULL REFERENCES planos(codigo),
    status        VARCHAR(14) NOT NULL CHECK (status IN ('ATIVA', 'CANCELADA', 'INADIMPLENTE')),
    inicio        DATE        NOT NULL DEFAULT current_date,
    fim           DATE,
    criado_em     TIMESTAMP   NOT NULL DEFAULT now()
);
-- no máximo uma assinatura ativa por tutor
CREATE UNIQUE INDEX uq_assinatura_ativa ON assinaturas (usuario_id) WHERE status = 'ATIVA';

-- Planos conforme o documento do projeto
INSERT INTO planos (codigo, nome, preco_mensal, vouchers_mes, desconto_pct) VALUES
    ('SILVER',   'Pet Silver',   89.90, 2, 10),
    ('GOLD',     'Pet Gold',    119.90, 3, 25),
    ('PLATINUM', 'Pet Platinum',179.90, 5, 35);

INSERT INTO servicos (codigo, nome) VALUES
    ('BANHO',           'Banho'),
    ('TOSA_HIGIENICA',  'Tosa Higiênica'),
    ('TOSA_GERAL',      'Tosa Geral'),
    ('TOSA_ESTILIZADA', 'Tosa Estilizada');

INSERT INTO plano_servicos (plano_codigo, servico_codigo) VALUES
    ('SILVER',   'BANHO'), ('SILVER',   'TOSA_HIGIENICA'),
    ('GOLD',     'BANHO'), ('GOLD',     'TOSA_HIGIENICA'), ('GOLD', 'TOSA_GERAL'),
    ('PLATINUM', 'BANHO'), ('PLATINUM', 'TOSA_HIGIENICA'), ('PLATINUM', 'TOSA_ESTILIZADA');
