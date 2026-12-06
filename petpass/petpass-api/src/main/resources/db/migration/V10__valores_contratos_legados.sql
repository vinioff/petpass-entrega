-- A V5 deixou o preço e a cota opcionais para contratos anteriores à sua instalação.
UPDATE assinaturas a SET preco_aplicado = coalesce(a.preco_aplicado,p.preco_mensal),
    vouchers_mes_aplicado = coalesce(a.vouchers_mes_aplicado,p.vouchers_mes)
FROM planos p WHERE a.plano_codigo=p.codigo
    AND (a.preco_aplicado IS NULL OR a.vouchers_mes_aplicado IS NULL);
