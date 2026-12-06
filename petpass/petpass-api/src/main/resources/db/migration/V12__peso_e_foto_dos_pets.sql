ALTER TABLE pets ADD COLUMN peso_kg NUMERIC
    CHECK (peso_kg > 0 AND peso_kg < 'Infinity'::numeric);

CREATE TABLE pet_fotos (
    pet_id       UUID PRIMARY KEY REFERENCES pets(id) ON DELETE CASCADE,
    content_type VARCHAR(30) NOT NULL,
    conteudo     BYTEA NOT NULL
);
