INSERT INTO servicos (codigo, nome) VALUES
    ('CORTE_UNHAS',       'Corte de unhas'),
    ('ESCOVACAO_PELAGEM', 'Escovação da pelagem'),
    ('BANHO_SECO',        'Banho a seco'),
    ('HIDRATACAO_PELAGEM','Hidratação da pelagem'),
    ('DESEMBOLO_PELAGEM', 'Desembolo da pelagem');

INSERT INTO plano_servicos (plano_codigo, servico_codigo) VALUES
    ('SILVER',   'CORTE_UNHAS'), ('SILVER',   'ESCOVACAO_PELAGEM'),
    ('GOLD',     'CORTE_UNHAS'), ('GOLD',     'ESCOVACAO_PELAGEM'),
    ('PLATINUM', 'CORTE_UNHAS'), ('PLATINUM', 'ESCOVACAO_PELAGEM'),
    ('GOLD',     'BANHO_SECO'),  ('GOLD',     'HIDRATACAO_PELAGEM'),
    ('PLATINUM', 'BANHO_SECO'),  ('PLATINUM', 'HIDRATACAO_PELAGEM'),
    ('PLATINUM', 'DESEMBOLO_PELAGEM');
