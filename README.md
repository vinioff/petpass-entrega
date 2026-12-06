# Pet Pass

Projeto acadêmico de credenciamento de lojas, adesão a planos e resgate de vouchers. O portal tem mapa público, área do tutor, painel do lojista, administração e assistente opcional. O aplicativo Android reúne as funções de tutor e integra o catálogo de parceiros e o resgate à API.

## Portal

1. Instale Docker e Docker Compose V2.
2. Em um projeto Firebase de desenvolvimento, habilite a autenticação por e-mail e senha e registre um app Web. Preencha a configuração de cliente em `petpass/petpass-portal/portal/firebase-config.js`. Use o mesmo ID de projeto na API e no Android. Confira os domínios autorizados do Firebase para o endereço local.
3. Entre em `petpass/` e copie o modelo de configuração.

   ```sh
   cd petpass
   cp .env.example .env
   chmod 600 .env
   ```

4. Preencha `FIREBASE_PROJECT_ID` e três senhas distintas em `DB_ADMIN_PASSWORD`, `DB_MIGRATION_PASSWORD` e `DB_PASSWORD`. Para administrar credenciamentos, crie uma conta Firebase e configure `ADMIN_FIREBASE_UID` e `ADMIN_EMAIL`. Para habilitar respostas com IA, configure `GROQ_API_KEY` no ambiente local.
5. Valide o Compose, suba os serviços e abra o portal.

   ```sh
   docker compose config --quiet
   docker compose up -d --build --wait
   ```

   [Portal local](http://localhost:3000/portal/) · [Mapa](http://localhost:3000/portal/#mapa) · [Termos](http://localhost:3000/portal/#termos) · [Privacidade](http://localhost:3000/portal/#politica-de-privacidade)

A API fica na mesma origem em `/v1/`. Na adesão pelo portal, o tutor escolhe a loja, que ativa o plano no painel. Eventual pagamento é combinado fora do Pet Pass. O Pix fictício pertence ao fluxo legado de demonstração.

## Android

O código do app está na [branch `android`](https://github.com/vinioff/petpass-entrega/tree/android). Use um checkout dessa branch para seguir os passos abaixo.

1. Abra `android/` no Android Studio. Para compilar pela linha de comando, use JDK 21 e Android SDK Platform 36, com `ANDROID_HOME` ou `sdk.dir` no arquivo local `android/local.properties`. O app exige Android 13 ou superior (API 33).
2. No mesmo projeto Firebase usado no portal, registre o aplicativo Android com o pacote `com.petpass.tutor`. Baixe `google-services.json` e coloque-o em `android/app/` na sua máquina. Configure o Firestore e suas regras para os fluxos móveis que o utilizam. Mantenha o arquivo de configuração do app fora dos commits.
3. A partir da raiz do repositório, rode os testes e gere o APK de depuração.

   ```sh
   cd android
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```

4. Abra o app em um emulador ou instale `app/build/outputs/apk/debug/app-debug.apk`. O emulador usa `http://10.0.2.2:3000`. Para um aparelho físico em rede controlada, use `-PpetpassApiBaseUrl=http://IP_DO_COMPUTADOR:3000` no build e configure `PETPASS_BIND_ADDRESS` para um endereço acessível ao aparelho. Builds de release usam `-PpetpassReleaseApiBaseUrl=https://SEU_DOMINIO`.

## Documentação

- [Guia de operação do portal](petpass/LEIA-ME.md) e [integração do Android](petpass/docs/INTEGRACAO_APP_MOBILE.md)
- [Assistente e Groq](petpass/docs/CHATBOT.md), [mapa de dados](petpass/docs/LGPD_MAPA_DE_DADOS.md) e [credenciais](petpass/docs/SEGREDOS.md)
- [Documentação do projeto (PDF)](petpass/docs/Pet-Pass-Documentacao.pdf), [guia local (PDF)](petpass/docs/Pet-Pass-Como-Executar.pdf) e [referência da API (PDF)](petpass/docs/Pet-Pass-Referencia-da-API.pdf)
- [Relatório de homologação anterior](petpass/RELATORIO_FINAL.md)

Use um ambiente Firebase de desenvolvimento e contas descartáveis para homologação. As configurações de execução, a chave Groq e os arquivos de dados são locais. Os PDFs registram uma versão anterior do projeto. Para configurar esta entrega, siga os passos acima e os guias Markdown.

## Pendências de operação

O build de depuração pode ser validado com uma configuração Firebase fictícia. Para testar login, Firestore e integração no aparelho, configure um projeto de homologação. Habilite Groq separadamente se for testar respostas com IA. Os Termos e a Política de Privacidade do portal estão em revisão e o [mapa de dados](petpass/docs/LGPD_MAPA_DE_DADOS.md#pontos-a-fechar-antes-da-versão-final) registra as definições pendentes.
