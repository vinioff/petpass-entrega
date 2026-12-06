# Pagamento simulado no fluxo legado do Pet Pass

O portal atual oferece adesão com ativação no painel da loja. Eventual pagamento é combinado diretamente com a loja. As etapas abaixo documentam o fluxo anterior de demonstração.

No fluxo legado, o pagamento é **simulado**: o sistema se comporta como se houvesse um banco, mas nenhum dinheiro real é cobrado e **nenhum dado de cartão é digitado ou guardado**.

**O caminho do tutor, passo a passo:**

1. O tutor abre **Planos**, escolhe Silver, Gold ou Platinum e clica em **Assinar**.
2. O plano **ainda não vale**: a assinatura fica como **"Aguardando pagamento"**. O sistema cria uma **cobrança** com o valor do plano e mostra um **Pix de mentira** (código "copia e cola" fictício e um QR).
3. O tutor "paga": no modo demonstração aparece o botão **"Simular pagamento"**. Num sistema real, quem avisaria o servidor seria o banco. Aqui o botão faz exatamente o mesmo caminho que o aviso do banco faria.
4. **Só o servidor** decide que pagou. Ele marca a cobrança como **Paga**, a assinatura vira **Ativa** e as cotas do mês (2, 3 ou 5 vouchers) ficam liberadas para resgate. O navegador nunca ativa nada sozinho.
5. **Todo mês**, na data de renovação, o sistema cria **uma nova cobrança**. Se ela **não for paga em 3 dias**, a assinatura vira **Inadimplente** e os resgates ficam bloqueados. Pagou depois, volta a **Ativa**.
6. **Cancelar:** a assinatura vira **Cancelada** na hora e **não há reembolso** (regra provisória, isolada em um ponto do código).
7. **Trocar de plano:** vale na hora; o contador de vouchers usados no mês continua; a cobrança do plano novo só vem na próxima renovação (sem cálculo proporcional). Regra provisória.

**Estados:** assinatura = `AGUARDANDO_PAGAMENTO` → `ATIVA` → `INADIMPLENTE` → `CANCELADA`. Cobrança = `PENDENTE` → `PAGA` ou `VENCIDA`.

**Por que é seguro mesmo sendo simulado:**
- Ativação só por confirmação **no servidor**, e repetir a confirmação **não cobra nem ativa duas vezes** (idempotente).
- O botão de simulação só existe com `PAGAMENTO_MODO=simulado` e a API **recusa subir em produção real** sem uma flag explícita de demonstração.
- Para trocar por um gateway de verdade no futuro (Mercado Pago, Asaas...), só se implementa uma interface `GatewayPagamento`; as regras acima não mudam. Cartão sempre em checkout hospedado do gateway, nunca no nosso servidor.
