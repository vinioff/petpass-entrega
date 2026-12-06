# Credenciais do Pet Pass

O ZIP original circulou com o arquivo .env. Considere comprometidas a chave Groq e as senhas de petpass, petpass_migrator e petpass_app. A remoção do arquivo do pacote não revoga o acesso.

## Rotação pelo Vini

1. No console da Groq, revogue a chave distribuída. Confira o histórico de uso desde a circulação do ZIP. Crie uma chave de projeto por ambiente e configure os limites de uso e os alertas de gasto disponíveis no painel. O chatbot tem também um teto diário próprio.
2. Faça backup do PostgreSQL. Gere três senhas diferentes com um gerenciador ou com openssl rand -hex 24. No terminal privado da instância, abra `docker compose exec db psql -U petpass -d petpass` e execute, uma por vez, `\password petpass`, `\password petpass_migrator` e `\password petpass_app`. O psql pede o valor sem colocá-lo no histórico da linha de comando. A alteração equivale a ALTER ROLE. Alterar apenas o .env não altera papéis de um volume existente.
3. Atualize os valores no gerenciador e recrie os contêineres afetados durante a janela de manutenção. Confirme a saúde do banco, da API e do chat. Anote data, responsável e impacto no registro da equipe, sem anexar os valores. Remova cópias antigas do ZIP dos canais que você controla.
4. Se o conteúdo foi versionado, localize os commits com um scanner que oculte os valores. Coordene a limpeza do histórico e dos clones com a equipe. A revogação tem prioridade. O GitHub usado nesta entrega tinha um commit e um ZIP, inspecionado também por dentro.

| Credencial | Consumidor | Quem administra |
|---|---|---|
| DB_ADMIN_PASSWORD | Inicialização/administração do PostgreSQL | Responsável pelo banco |
| DB_MIGRATION_PASSWORD | Flyway na API e criação inicial do papel | Responsável por migrações |
| DB_PASSWORD | Papel petpass_app da API e criação inicial do papel | Operação da API |
| GROQ_API_KEY | Processo Python do chat | Responsável pelo projeto Groq |
| Login de demonstração | Firebase Auth e usuário de teste | Cada participante usa sua conta |
| ID token | Navegador/app, Nginx e serviços que validam a sessão | O SDK renova por usuário |

O identificador Web do Firebase é público. Restrinja a chave às APIs e origens adequadas no Google Cloud. Preencha a configuração do projeto nos arquivos de ambiente local. A API usa as chaves públicas de assinatura do Firebase. Não copie credencial de conta de serviço.

## Desenvolvimento e AWS

No computador, copie .env.example para .env, aplique chmod 600 e preencha fora do Git. O modo simulado em prod exige PAGAMENTO_MODO=simulado e DEMONSTRACAO=true. A chave Groq é opcional. Use senhas de banco distintas, com ao menos 12 caracteres, sem valores de exemplo.

Na EC2, armazene SecureStrings em /petpass/prod/ com os quatro nomes da tabela. A role da instância precisa de ssm:GetParameter nos quatro parâmetros e de kms:Decrypt na chave correspondente. Restrinja quem pode alterar parâmetros, ler o arquivo, controlar o Docker e assumir a role. A partir da raiz do projeto execute `deploy/carregar-segredos.sh`. O script requer AWS CLI, grava atomicamente com modo 0600 e preserva configuração adicional. Ele aceita letras, números, ponto, sublinhado e hífen nas credenciais do dotenv. Rotacione a chave por ambiente.

Como alternativa, defina DB_ADMIN_PASSWORD_FILE, DB_MIGRATION_PASSWORD_FILE, DB_PASSWORD_FILE ou GROQ_API_KEY_FILE usando caminhos absolutos dos arquivos no host. Cada serviço monta apenas seus segredos. No Compose local, os secrets de arquivo são bind mounts. Garanta leitura pelo UID do serviço, por exemplo arquivo 0444 dentro de diretório 0700 do operador, ou ACL apropriada em Linux. Não copie esses arquivos para os contextos de build. A configuração por arquivo tem precedência. Para o JAR isolado use DB_PASSWORD_FILE e DB_MIGRATION_PASSWORD_FILE e informe também o URL e o usuário do Flyway.

## Verificação

Na árvore de código, com Git e Gitleaks v8 instalados, rode `git config core.hooksPath .githooks`, `gitleaks dir --redact .` e `gitleaks git --log-opts=--all --redact .`. Em entregas compactadas, verifique também os arquivos extraídos e as permissões. Não use git log -p sem redigir os valores. Em uma máquina privada confira `docker history --no-trunc IMAGEM` e verifique o tar gerado por docker save, inclusive camadas anteriores. Os Dockerfiles usam listas explícitas de arquivos. Segredos só entram na execução.

## Decisão de credenciamento

A API exige JWT válido com audiência e emissor do projeto Firebase. O e-mail declarado por um token válido pode ainda estar sem verificação. O risco de associação a e-mail não confirmado foi registrado para decisão do Vini. O lojista permanece pendente até a avaliação administrativa. Exigir email_verified para lojistas é uma decisão futura da equipe.
