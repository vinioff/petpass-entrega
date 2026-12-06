# Pet Pass

Portal acadêmico para visitantes, tutores, lojistas e administradores. O Firebase autentica a pessoa. A API consulta papel e status no PostgreSQL. A loja credenciada ativa no painel as adesões solicitadas pelo tutor. Eventual pagamento é combinado fora do Pet Pass. O Pix simulado está disponível para o fluxo legado de demonstração.

## Primeira subida

Instale Docker e Compose V2. Na raiz do pacote, crie o arquivo local de configuração.

```sh
cp .env.example .env
chmod 600 .env
```

Para o assistente virtual, defina `GROQ_API_KEY` (sem ela o site sobe normalmente e o chat responde "indisponível"). Defina senhas diferentes para `DB_ADMIN_PASSWORD` (bootstrap do PostgreSQL), `DB_MIGRATION_PASSWORD` (Flyway) e `DB_PASSWORD` (API). Use, por exemplo, três resultados de `openssl rand -hex 24`. Para demonstrar a cobrança, defina `PAGAMENTO_MODO=simulado` e `DEMONSTRACAO=true`. O perfil padrão é `prod`. Confirme que `FIREBASE_PROJECT_ID` e os dados públicos de `petpass-portal/portal/firebase-config.js` pertencem ao mesmo projeto Firebase.

Crie a conta administrativa no Firebase Auth e configure `ADMIN_FIREBASE_UID` e `ADMIN_EMAIL` com a conta escolhida. A API cria o perfil administrativo no primeiro startup. O cadastro público só aceita `TUTOR` e `LOJISTA`. Trocar o UID no arquivo pode cadastrar outro administrador e a conta anterior precisa ser revogada no banco explicitamente.

Para habilitar busca por endereço, informe seu contato institucional em `NOMINATIM_CONTACT`. A consulta é acionada pelo usuário, usa cache e permite no máximo uma consulta por segundo por instância. O pino e as coordenadas manuais ficam disponíveis sem esse serviço.

```sh
docker compose up -d --build --wait
docker compose ps
curl -fsS http://localhost:3000/health
```

Abra **http://localhost:3000/**. O Nginx é a única porta publicada e entrega o portal e a API sob a mesma origem. O PostGIS e a API ficam em rede Docker. O volume `postgres-data` mantém os dados. O Flyway usa seu próprio usuário, e a API opera com permissões de aplicação. O seed fictício só roda no perfil `dev`, recomendado apenas com um projeto Compose e volume separados.

Para cadastrar uma conta, abra **http://localhost:3000/portal/#cadastro** pelo Compose. O Nginx encaminha o cadastro para `http://localhost:3000/v1/me`. Se usar `http://127.0.0.1:3000` e tiver um `.env` de uma instalação anterior, adicione essa origem a `CORS_ORIGINS` junto com `http://localhost:3000` e execute `docker compose up -d --build --wait api portal`. Se o Firebase já tiver criado a conta em uma tentativa anterior, use **Entrar** com o mesmo e-mail e conclua o perfil no formulário.

## Homologação acadêmica

1. Cadastre um lojista. Escolha UF, cidade e CEP ou digite os dados manualmente. Clique no mapa ou use o endereço para posicionar o pino. Salve.
2. Entre com a conta de admin em outro navegador. Aprove a loja e confirme que ela aparece no mapa público. Recuse outra loja com um motivo e confira que ela permanece fora do mapa.
3. Como tutor, solicite adesão a um plano em uma loja credenciada e confira o estado em Minha assinatura. Na conta da loja escolhida, abra Solicitações de adesão e ative o plano.
4. Gere um check-in pelo painel da loja e resgate o código com a conta do tutor. Verifique o saldo, Relatórios e o CSV. Cancele o atendimento e confira a devolução da cota no histórico.
5. Revogue o acesso de uma loja de homologação com autorização da equipe e confira que gerar check-in e cancelar atendimento ficam bloqueados.

Troca de plano imediata. O limite do plano novo se aplica à contagem já utilizada pelo tutor no mês de São Paulo. Cancelar atendimento devolve uma unidade. Cancelar assinatura encerra o contrato e preserva as utilizações do mês. Relatórios mostram quantidades validadas, pois o repasse não foi definido. Parceiros aparecem publicamente só com aprovação e coordenadas. A lista pública retorna até 500 lojas por busca. Estados ficam fixos na interface e municípios carregam pelo IBGE, com entrada manual quando necessário.

## Implantação na AWS

1. Prepare uma EC2 Linux x86_64 com Docker, Compose V2 e saída HTTPS para imagens, dependências, chaves Firebase, Nominatim opcional e `api.groq.com` (assistente virtual). Use EBS persistente e criptografado para os dados Docker. Proteja acesso administrativo com IAM e Session Manager.
2. Copie o pacote e crie o `.env` com permissão `0600`. Mantenha `SPRING_PROFILES_ACTIVE=prod`, defina `PETPASS_BIND_ADDRESS=0.0.0.0`, `PETPASS_PORT=3000` e `CORS_ORIGINS=https://petpass.seudominio.com`. Confira os UIDs, o projeto Firebase e os segredos. O perfil `prod` recusa projeto Firebase vazio e decoders adicionais.
3. Crie um ALB público com duas sub-redes em AZs distintas, listener HTTPS com certificado do ACM validado e redirecionamento HTTP para HTTPS. Crie target group HTTP na porta 3000 com health check `/health`. No Security Group da EC2, aceite 3000 apenas do grupo do ALB.
4. Aponte o DNS do domínio ao ALB. Habilite Email/Senha no Firebase e cadastre o domínio do portal em Authentication → Settings → Authorized domains.
5. Execute `docker compose up -d --build --wait`. Valide `https://petpass.seudominio.com/health`, login real e as provas de homologação. Confirme os caminhos de check-in e resgate na versão instalada do app móvel.
6. Configure alarmes de alvo indisponível, 5xx, disco e falha de backup. Esta topologia usa uma instância de API e de banco. O limite de resgate em memória vale por instância.

## Assistente virtual (chat)

Serviço `chat` (Flask + Groq) em `petpass-chat/`. A raiz do site (`/`) mostra a página de apresentação; o botão "Abrir o protótipo navegável" leva ao portal em `/portal/`, e só ali aparecem login, mapa e o chat. O botão 🐾 do portal (`portal/chat.js` e `portal/chat.css`) fala só com o Nginx em `/chat-api/...`, que repassa ao contêiner `chat` (não publicado). Teste rápido depois de subir:

```sh
curl -s -X POST http://localhost:3000/chat-api/start -H 'Content-Type: application/json' -H 'X-Chat-Consentimento: 1' -d '{"session_id":"teste"}'
```

- **Identidade.** O widget manda o token do login. O chat confere com `GET /v1/me` na API; o id do cliente nunca vem do navegador. Visitante sem login conversa sobre planos e parceiros. Memória, vouchers e avisos valem só para `TUTOR`.
- **Dados reais.** Planos vêm de `GET /v1/planos`. Assinatura e vouchers do mês vêm de `/v1/tutor/assinatura` e `/v1/tutor/cotas`. O chat não guarda assinatura própria e não contrata, troca nem cancela plano: leva o tutor às telas do portal por botões.
- **O que o chat guarda** (volume `chat-data`, SQLite): nome e porte do pet, agendamentos combinados na conversa e avisos. Não guarda CPF nem e-mail. As mensagens são enviadas ao Groq para gerar a resposta: informe isso na política de privacidade.
- **Avisos.** Lembrete 24 h e 2 h antes de um combinado e aviso de vouchers sobrando na última semana do mês (fuso de São Paulo).
- **Limitação conhecida.** O portal não tem agendamento: o combinado fica só no chat e o pet shop **não** recebe pedido. O assistente avisa isso ao tutor.
- **Operação.** Uma instância, um processo (histórico e agendador ficam em memória). Limite de 10 requisições de início/conversa por minuto por IP e 120 no total. Para escalar, mova o histórico para Redis e o agendador para um job único.

## Backup e restauração

Agende um dump diário e antes de cada mudança. Mantenha cópias criptografadas fora da EC2, por exemplo em um bucket S3 com SSE-KMS e política de retenção aprovada pela equipe. Ensaie a recuperação em outro host, preservando a versão do PostGIS.

```sh
docker compose exec -T db pg_dump -U petpass -d petpass -Fc > petpass.dump
docker compose exec -T db createdb -U petpass petpass_restore
docker compose exec -T db pg_restore --exit-on-error -U petpass -d petpass_restore < petpass.dump
docker compose exec -T db psql -U petpass -d petpass_restore -c 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;'
```

Compare contagens de usuários, estabelecimentos e consumos. A sequência usa um banco separado para teste e preserva o banco ativo. Para recuperação operacional no mesmo banco, planeje uma janela, restaure num volume de homologação e valide permissões, Flyway e a API antes da troca.

### Atualização de instalações antigas

O script de inicialização de credenciais roda apenas num volume vazio. Bancos e volumes antigos precisam de migração controlada. Preserve o backup do volume e os dumps e use um projeto/volume novo para ensaio. Transfira as tabelas restauradas para o usuário das migrações, reaplique as permissões de runtime do script `deploy/banco-init.sh` para as tabelas já existentes e execute o startup em homologação primeiro.

A V5 foi modificada para preencher `consumos.usuario_id` a partir da assinatura antes de exigir `NOT NULL`. Tokens V2 são transformados em SHA-256 e check-ins pendentes dessa geração expiram. Em base ainda na V4, aplique as migrações normalmente. Em base com a V5 **original já aplicada**, o Flyway vai sinalizar o checksum antigo `840570926` contra o atual `327839811`. Após backup e conferência das colunas e FKs da V5 original em uma cópia, valide que esta é a única divergência e use `flyway repair` com as mesmas migrations e credenciais de migração. Em seguida rode `migrate` para V6/V7. Preserve o histórico de produção até o ensaio passar. Se o checksum encontrado for diferente ou houver outros erros, investigue antes de reparar. Não desative a validação.

## Testes da API

Com Java 21 e PostgreSQL/PostGIS de teste acessível, execute `./mvnw verify` em `petpass-api/`. Configure `DB_URL`, `DB_USER` e `DB_PASSWORD` para a base de teste. O Compose padrão mantém o banco interno. Os testes de cota e de claims JWT foram adicionados aos 12 originais.


## Documentos para a equipe

- [Regras de pagamento](docs/PAGAMENTO.md)
- [Segredos, AWS e resposta ao vazamento](docs/SEGREDOS.md)
- [Memória, consentimento e limites do chat](docs/CHATBOT.md)
- [Mapa de dados e retenção](docs/LGPD_MAPA_DE_DADOS.md)
- [App mobile, seed de demonstração e Postman](docs/INTEGRACAO_APP_MOBILE.md)
- [Relatório e provas](RELATORIO_FINAL.md)

No cadastro inicial da loja marque o pino manualmente. A busca de endereço fica disponível com login e permite 1 chamada/s e 30/h por usuário, além do limite do Nominatim. Uma loja recusada vê o motivo em Início e Perfil. Após salvar as correções, use Reenviar para análise no Perfil.

### Ensaiar o backup das duas bases

Em uma janela sem alterações de usuários, faça o dump PostgreSQL descrito acima e o snapshot SQLite no mesmo período. Proteja também os arquivos exportados com permissões e criptografia.

```sh
umask 077
docker compose exec -T db pg_dump -U petpass -d petpass -Fc > petpass.dump
docker compose exec -T chat python backup.py salvar > chat-backup.db
```

Para o ensaio, use um projeto Compose separado, imagem da mesma versão e volumes novos. Suba somente o banco, crie a base petpass_restore e restaure com pg_restore como no exemplo anterior. Para o SQLite, execute no novo projeto antes de iniciar o chat:

```sh
docker compose -p petpass-restauro run --rm --no-deps -T chat python backup.py restaurar < chat-backup.db
docker compose -p petpass-restauro run --rm --no-deps -T chat python backup.py conferir
```

O utilitário usa o backup online do SQLite, verifica integridade e recusa sobrescrever um banco existente. Compare as contagens das tabelas e verifique acesso às contas restauradas. Antes de usar um backup em produção, reconcilie as exclusões feitas desde a cópia. Mantenha o histórico com retenção aprovada.

### Testes, Git e AWS

Rode `./mvnw test` em petpass-api com Java 21 e PostgreSQL/PostGIS descartável. Informe DB_URL, DB_USER, DB_PASSWORD e, se usar papéis separados, SPRING_FLYWAY_URL, SPRING_FLYWAY_USER e SPRING_FLYWAY_PASSWORD. O usuário da migração precisa ter permissão para aplicar o schema e o de runtime para executar os testes. Para a suíte Python siga docs/CHATBOT.md. Na raiz rode `gitleaks dir --redact .`; após clonar a árvore como código, ative o hook com `git config core.hooksPath .githooks`.

Na AWS use a role de instância para ler SecureStrings com `deploy/carregar-segredos.sh`. Para rotacionar um volume já existente siga docs/SEGREDOS.md. O histórico de imagem e as camadas devem ser conferidos a cada release.

Para rodar os testes Java em um contêiner, prepare uma base descartável acessível a partir dele e guarde as variáveis de configuração num arquivo privado. A partir de petpass-api, use:

```sh
docker build --target maven -t petpass-testes .
docker run --rm --env-file /caminho/privado/test-db.env petpass-testes sh mvnw -B -ntp test
```

As senhas de teste são fornecidas ao contêiner em execução. A subida padrão do Compose funciona com o builder clássico e com o BuildKit.
