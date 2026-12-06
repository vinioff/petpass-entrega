# Pet Pass API

API em **Spring Boot** do Pet Pass (SENAI/UNISENAI): parceiros geolocalizados, perfil de usuário, assinaturas e check-in por QR Code. Atende o app mobile, o portal web do lojista e o chatbot.

> Projeto adaptado do material de aula (ImagemPeças). O esqueleto em camadas `application / domain / infra`, o padrão de Specifications e o docker-compose foram reaproveitados.

## Tecnologias

- Java 21 (LTS)
- Spring Boot 4.1.0 (Web MVC, Data JPA, Validation)
- PostgreSQL 16 + PostGIS (via Docker)
- Flyway (migrações do banco)
- springdoc-openapi (Swagger)
- Lombok
- Maven (wrapper incluso)

## Como rodar

1. Copie `.env.example` para `.env` e ajuste a senha (opcional em desenvolvimento).
2. Suba o banco:

   ```bash
   docker compose up -d
   ```

3. Inicie a aplicação com o perfil `dev` (carrega parceiros fictícios para testar o mapa):

   ```bash
   SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
   ```

   No Windows (PowerShell): `$env:SPRING_PROFILES_ACTIVE="dev"; ./mvnw spring-boot:run`

- API: `http://localhost:8080`
- Swagger: `http://localhost:8080/swagger-ui/index.html`
- pgAdmin: `http://localhost:15432`

## Endpoints implementados

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `GET` | `/v1/parceiros?categoria=BANHO_E_TOSA&query=texto` | Lista parceiros ativos, com filtros opcionais |
| `GET` | `/v1/parceiros/proximos?lat=-23.56&lng=-46.65&raioKm=5` | Parceiros num raio (máx. 50 km), do mais perto ao mais longe |
| `GET` | `/v1/parceiros/{id}` | Detalhe de um parceiro |
| `GET` | `/v1/imagens/{id}` | Entrega uma imagem (logo ou capa de loja). Público, com cache de 1 dia |
| `GET` | `/v1/me` | O cadastro do usuário logado (papel e status). 404 se a conta do Firebase ainda não tem cadastro |
| `POST` | `/v1/me` | Primeiro acesso: cria o usuário (tutor nasce `ATIVO`, lojista nasce `PENDENTE`). Exige aceite da LGPD |
| `GET` | `/v1/estabelecimento` | A loja do lojista logado |
| `POST` | `/v1/estabelecimento` | Cadastro da loja (nome, CNPJ, categoria). A loja nasce inativa até o credenciamento |
| `PUT` | `/v1/estabelecimento/logo` e `/capa` | Troca a imagem da loja do lojista logado (multipart, campo `arquivo`, PNG ou JPEG até 2 MB) |
| `GET` | `/v1/planos` | Planos Silver, Gold e Platinum, com serviços, vouchers e desconto |
| `GET` | `/v1/planos/{codigo}` | Um plano (`SILVER`, `GOLD` ou `PLATINUM`) |

## CORS

O portal web roda em outra origem, então a API libera as origens de `app.cors.allowed-origins` (variável `CORS_ORIGINS`). O padrão de desenvolvimento aceita `localhost` nas portas 3000, 5173, 5500, 8000 e 63342 (servidor embutido do IntelliJ), e páginas abertas direto do disco (`null`). Em produção, defina `CORS_ORIGINS` com o endereço real do portal.

## Banco de dados

Schema versionado em `src/main/resources/db/migration`:

- `V1__base.sql`: usuários, pets, estabelecimentos (com índice geoespacial), planos, serviços e assinaturas. Já traz os 3 planos do projeto.
- `V2__checkins.sql`: sessões de check-in (token do QR e código manual) e consumos de vouchers.

O Hibernate roda com `ddl-auto: validate`: quem altera o schema é o Flyway. Para mudar uma tabela, crie um novo arquivo `V3__descricao.sql`; nunca edite um já aplicado.

## Login (Firebase Auth)

O login acontece no Firebase (e-mail e senha); a API só **confere o token** (JWT) que o app e o portal mandam em `Authorization: Bearer <token>`. A senha nunca passa por aqui.

- A API valida a assinatura, a validade, o emissor (`https://securetoken.google.com/<projeto>`) e a audiência (`<projeto>`). Defina o projeto com a variável **`FIREBASE_PROJECT_ID`**:

  ```bash
  env FIREBASE_PROJECT_ID=seu-project-id SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
  ```

- Todas as rotas exigem login, **exceto** `GET /v1/planos`, `GET /v1/imagens/{id}` e o Swagger.
- O papel (`TUTOR` ou `LOJISTA`) e o status ficam no Postgres. O cliente só pede o tipo de conta no primeiro acesso; quem decide é a API, e uma conta nunca troca de papel depois.
- Sem `FIREBASE_PROJECT_ID`, a API sobe normalmente, mas qualquer rota protegida responde 401.

### Aprovar um lojista (por enquanto, à mão)

O lojista se cadastra como `PENDENTE` e a loja como inativa (não aparece para os tutores). Para aprovar:

```bash
docker compose exec db psql -U postgres -d petpass -c "UPDATE usuarios SET status='ATIVO' WHERE email='lojista@exemplo.com';"
docker compose exec db psql -U postgres -d petpass -c "UPDATE estabelecimentos SET ativo=true WHERE cnpj='11222333000181';"
```

## Imagens (logo e capa das lojas)

As imagens ficam na tabela `imagens` (coluna `bytea`), separada de `estabelecimentos` para que listar parceiros nunca carregue os arquivos. O formato é conferido pelos **bytes** do arquivo (PNG ou JPEG), não pelo Content-Type enviado pelo cliente, e o limite é `app.imagens.max-bytes` (2 MB). Ao trocar uma imagem, a anterior é apagada.

## Próximos passos

- [x] Login com Firebase Auth, `GET/POST /v1/me`, cadastro da loja
- [ ] Tela de aprovação de lojistas (hoje é por SQL)
- [ ] `PATCH /v1/me`, foto de perfil (`PUT /v1/me/foto`) e pets
- [ ] Planos e assinaturas
- [ ] Check-in: `POST /v1/checkins`, `GET /v1/checkins/{id}`, `POST /v1/checkins/redeem`
- [ ] Relatórios financeiros

## Requisitos funcionais (rascunho para revisão)

| ID | Descrição |
| :--- | :--- |
| **RF01** | O sistema deve permitir que o usuário se autentique como tutor ou lojista. |
| **RF02** | O sistema deve permitir que o usuário edite seu perfil (dados pessoais e foto). |
| **RF03** | O sistema deve validar formato (PNG, JPEG) e tamanho da foto de perfil. |
| **RF04** | O sistema deve exibir parceiros credenciados num mapa e permitir busca por categoria, nome e proximidade. |
| **RF05** | O sistema deve apresentar os planos Silver, Gold e Platinum e permitir a assinatura. |
| **RF06** | O sistema deve permitir que o lojista gere um QR Code de check-in para um serviço. |
| **RF07** | O sistema deve permitir que o tutor valide o check-in lendo o QR Code (ou digitando o código). |
| **RF08** | O sistema deve controlar a cota mensal de vouchers e os serviços incluídos em cada plano. |
| **RF09** | O sistema deve gerar relatórios financeiros e de consumo por parceiro. |
| **RF10** | O sistema deve permitir a exclusão da conta e dos dados pessoais (LGPD). |
