# Login do app e teste no Postman

Configure o app e o portal no mesmo projeto Firebase. Cada pessoa entra com a própria conta. O SDK obtém um ID token de aproximadamente uma hora e o renova. A API decide papel e status no PostgreSQL. Não use token fixo, token de administrador, arquivo .env ou chave Groq no app.

A URL local padrão é http://localhost:3000/v1. No emulador Android use http://10.0.2.2:3000/v1 se o Docker está no computador hospedeiro. Num aparelho físico, informe o IP do computador na rede de testes e configure PETPASS_BIND_ADDRESS nesse IP. Use uma rede controlada e contas descartáveis. Para redes externas, use HTTPS no túnel temporário ou no domínio do ALB. Produção: https://[PREENCHER-DOMINIO]/v1. Somente o Nginx deve publicar porta.

Para testar num aparelho conectado por USB, mantenha a porta 3000 publicada no loopback e execute `adb reverse tcp:3000 tcp:3000`. No diretório `android`, monte o APK com `./gradlew :app:assembleDebug -PpetpassApiBaseUrl=http://127.0.0.1:3000`.

**Buscar lojas** consulta `GET /v1/parceiros` com o token Firebase e mostra as lojas ativas da API, inclusive as que ainda não têm coordenadas ou agendamento no app. Durante a transição, inclui também as lojas ativas de `petshops` do Firestore. Quando o ID coincide ou o nome e o endereço completos coincidem após normalização, a mesma unidade aparece uma vez, com os dados da API e o vínculo de agendamento existente. A busca por nome ou endereço ignora acentos e maiúsculas.

Exemplo para um cliente JavaScript com Firebase Auth e sessão de teste já iniciada:

```js
const idToken = await getAuth().currentUser.getIdToken();
const resposta = await fetch(base + "/me", {
  headers: { Authorization: "Bearer " + idToken }
});
if (!resposta.ok) throw new Error("Sessão ou cadastro indisponível");
const perfil = await resposta.json();
```

## Seed das duas contas de demonstração

No Firebase Authentication de homologação, habilite Email/Senha e crie dois usuários de teste com senhas distintas, descartáveis e guardadas no gerenciador da equipe. Copie o UID e o e-mail de cada usuário para DEMO_TUTOR_UID, DEMO_TUTOR_EMAIL, DEMO_LOJISTA_UID e DEMO_LOJISTA_EMAIL no .env local. Suba um projeto Compose separado com SPRING_PROFILES_ACTIVE=dev e volume novo. O seed cria os dois perfis de forma idempotente. O lojista começa pendente. Na primeira entrada, leia e aceite a versão dos termos. A conta lojista ainda precisa cadastrar a loja e ser aprovada. A API não cria senhas nem eleva perfis existentes. Em prod o seed permanece desligado.

## Postman

1. Em um ambiente local e privado do Postman configure `base`, `firebaseWebApiKey`, `emailTeste`, `senhaTeste` e `idToken`. Mantenha as credenciais em valores locais do Vault ou variáveis sensíveis. Não exporte valores nem sincronize a coleção com eles.
2. Faça POST em `https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={{firebaseWebApiKey}}`. Use JSON `{"email":"{{emailTeste}}","password":"{{senhaTeste}}","returnSecureToken":true}`. A web key vem da configuração pública do mesmo projeto.
3. Em pós-resposta, salve apenas no ambiente local: `if (pm.response.code === 200) pm.environment.set("idToken", pm.response.json().idToken);`. Configure Authorization → Bearer Token → `{{idToken}}` na coleção do Pet Pass. Refaça o login após expirar. Não imprima a resposta ou o token.
4. GET `{{base}}/me` retorna papel e status. Com 404, conclua o cadastro no portal ou envie POST /me com papel, nome, aceiteLgpd=true e termosVersao conforme a versão publicada. Quando termosAceitos divergir de termosVigentes, mostre os termos e, após consentimento, envie POST /me/termos com o campo versao. Com 401, confira expiração, emissor e projeto.

| Método | Caminho relativo à base /v1 | Uso |
|---|---|---|
| GET / POST | /me | Consultar ou cadastrar perfil |
| GET | /planos e /mapa | Catálogo e mapa públicos. X-Resultados-Truncados informa corte na lista |
| GET | /parceiros | Buscar lojas ativas com token Firebase. Aceita `query` por nome e `categoria` opcionais |
| GET | /tutor/adesoes/lojas | Escolher uma loja credenciada |
| POST | /tutor/adesoes | Solicitar adesão com `planoCodigo` e `lojaId` |
| GET | /tutor/assinatura | Consultar assinatura, unidade e situação |
| GET | /estabelecimento/adesoes | Listar as solicitações da própria unidade |
| POST | /estabelecimento/adesoes/{id}/ativar | Ativar o plano da solicitação |
| POST | /tutor/assinaturas | Contratação financeira legada com `planoCodigo` |
| PUT | /tutor/assinatura | Troca de plano legada com `planoCodigo` |
| POST | /tutor/assinatura/cancelar | Encerrar contrato legado |
| GET / POST | /tutor/pagamentos | Consultar cobranças e emitir ciclos devidos para contratos legados |
| POST | /tutor/pagamentos/{id}/simular | Confirmar cobrança legada própria no modo simulado |
| GET | /tutor/cotas | Total, usadas e restantes do mês |
| POST | /tutor/check-ins/resgatar | Envie codigo de 5 dígitos ou token do QR |
| GET | /tutor/consumos | Histórico paginado com mês opcional em mes=AAAA-MM |
| GET / DELETE | /me/dados (GET) e /me (DELETE) | Exportar e excluir a própria conta |

Erros de negócio usam Problem Details. Exemplo: HTTP 422 com `{"status":422,"code":"SUBSCRIPTION_REQUIRED","detail":"Você precisa de uma assinatura ativa"}`. Use code para decisões, como QUOTA_EXHAUSTED, PAYMENT_DISABLED e TERMS_REQUIRED. O filtro de autenticação pode responder 401 sem JSON.

## Adesão a plano por loja credenciada

Use `Authorization: Bearer <Firebase ID token>` nas rotas de adesão, assinatura e cotas. O tutor precisa ter conta ativa e termos aceitos. A área de solicitações exige conta lojista ativa, termos aceitos e uma loja aprovada vinculada à conta. O servidor identifica tutor e unidade a partir do usuário autenticado.

1. Leia `GET /v1/planos` para exibir `codigo`, `nome`, `servicos[].codigo`, `servicos[].nome` e `vouchersMes`. A tela de adesão omite o preço.
2. Use `GET /v1/tutor/adesoes/lojas?page=0&size=20`. A consulta inclui lojas aprovadas sem pino no mapa. Cada item traz `id`, `nome`, `endereco`, `bairro`, `cidade`, `uf`, `cep` e `telefone`. Campos de endereço e telefone podem ser nulos. Apresente os dados disponíveis e oriente “Combine os detalhes da adesão diretamente com a loja.”
3. Confirme o plano e a unidade e envie o pedido. Aguarde a resposta antes de aceitar um novo toque. Após uma falha de rede, reenvie o mesmo par `planoCodigo` e `lojaId` ou consulte `GET /v1/tutor/assinatura`.
4. A loja consulta `GET /v1/estabelecimento/adesoes?page=0&size=20`. Cada item traz `id` da adesão, `tutorNome`, `planoCodigo`, `planoNome`, `status` e `inicio`. Após confirmar com o tutor, a loja envia `POST /v1/estabelecimento/adesoes/{id}/ativar` sem corpo. A resposta é HTTP 200 com a mesma adesão em `ATIVA`. Uma repetição bem-sucedida mantém o mesmo identificador, data de início e saldo.
5. Atualize `GET /v1/tutor/assinatura` para exibir a situação e `GET /v1/tutor/cotas` para consultar o saldo. Em `AGUARDANDO_ATIVACAO`, apresente “Adesão solicitada” e indique que a loja precisa ativar o plano. `restantes` é zero e o resgate é bloqueado. Em `ATIVA`, apresente “Plano ativo” e o saldo retornado em `restantes`. O tutor pode resgatar um serviço elegível em qualquer loja ativa da rede com `POST /v1/tutor/check-ins/resgatar`, enviando `{"token":"<conteúdo do QR>"}` ou `{"codigo":"12345"}`.

As duas listas são paginadas. A resposta tem `itens`, `page`, `size`, `total` e `totalPaginas`. `page` começa em 0 e `size` aceita de 1 a 50. Uma lista vazia retorna `itens: []`.

### Solicitação e consulta

```http
POST /v1/tutor/adesoes
Authorization: Bearer <Firebase ID token do tutor>
Content-Type: application/json

{"planoCodigo":"SILVER","lojaId":"1120830c-f991-4c82-824c-59f8d109b231"}
```

O primeiro envio retorna HTTP 201. Um reenvio para o mesmo plano e unidade retorna HTTP 200 com a adesão existente, inclusive se a loja já tiver ativado o plano. `GET /v1/tutor/assinatura` retorna a mesma estrutura com a situação atual.

```json
{
  "id": "67929dca-a313-41d6-975c-ca5f855fc586",
  "planoCodigo": "SILVER",
  "status": "AGUARDANDO_ATIVACAO",
  "inicio": "2026-12-05",
  "fim": null,
  "precoMensal": null,
  "vouchersMes": 2,
  "unidade": {
    "id": "1120830c-f991-4c82-824c-59f8d109b231",
    "nome": "Pet Shop Centro",
    "endereco": "Avenida Paulista, 1000",
    "bairro": "Bela Vista",
    "cidade": "São Paulo",
    "uf": "SP",
    "cep": "01310100",
    "telefone": "(11) 3000-2000"
  }
}
```

Antes da ativação, `inicio` registra a data do pedido. Na ativação, passa a registrar o primeiro dia do plano no fuso de São Paulo.

```http
GET /v1/tutor/assinatura
Authorization: Bearer <Firebase ID token do tutor>

GET /v1/tutor/cotas
Authorization: Bearer <Firebase ID token do tutor>
```

Exemplo de saldo após ativar, antes do primeiro resgate do mês.

```json
{
  "planoCodigo": "SILVER",
  "mesReferencia": "2026-12-01",
  "total": 2,
  "usadas": 0,
  "restantes": 2,
  "servicosIncluidos": ["BANHO", "CORTE_UNHAS", "ESCOVACAO_PELAGEM", "TOSA_HIGIENICA"]
}
```

### Erros e compatibilidade

| HTTP | `code` | Quando ocorre |
|---|---|---|
| 400 | — | Corpo, UUID ou paginação inválidos |
| 401 | — | Token ausente, inválido ou expirado |
| 403 | `TERMS_REQUIRED`, `FORBIDDEN_ROLE`, `ACCOUNT_NOT_ACTIVE`, `MERCHANT_NOT_ACTIVE` | Conta sem termos aceitos, sem permissão ou inativa. A checagem de papel do lojista também pode retornar 403 sem `code` |
| 404 | `PLAN_NOT_FOUND` | Código de plano inexistente |
| 404 | `MERCHANT_NOT_FOUND` | Conta lojista sem unidade cadastrada |
| 404 | `ENROLLMENT_NOT_FOUND` | Adesão ausente ou vinculada a outra unidade |
| 404 | `SUBSCRIPTION_REQUIRED` | Tutor sem assinatura na consulta de assinatura ou cotas |
| 409 | `SUBSCRIPTION_ALREADY_ACTIVE` | Já existe assinatura ou pedido aberto para outro plano ou unidade |
| 409 | `ENROLLMENT_CHANGE_UNAVAILABLE` | Tentativa de trocar ou cancelar a adesão por loja pelas rotas legadas, ou de ativar uma adesão encerrada |
| 422 | `MERCHANT_NOT_ACTIVE` | Unidade escolhida não pode receber pedidos |
| 422 | `SUBSCRIPTION_REQUIRED`, `SERVICE_NOT_INCLUDED`, `QUOTA_EXHAUSTED` | Resgate bloqueado pelo estado da assinatura, elegibilidade do serviço ou saldo |

A adesão por loja não gera cobrança. `/v1/tutor/pagamentos` retorna uma lista vazia para a adesão atual, e a rotina de renovação financeira ignora esses registros. As rotas, estados financeiros e histórico dos contratos legados continuam disponíveis. Em uma assinatura legada, o objeto `unidade` está ausente. A lista da loja pode mostrar `CANCELADA` quando a conta do tutor é excluída e o registro recebe o tratamento de privacidade existente.

**Decisões pendentes.** Troca de plano, troca de unidade, cancelamento pelo tutor ou pela loja e renovação da adesão precisam de regras de produto. O fluxo atual mantém a adesão ativa e aplica a contagem mensal de vouchers já usada pelo resgate.
