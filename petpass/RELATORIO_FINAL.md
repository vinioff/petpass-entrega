# Pet Pass — relatório de entrega

Este relatório registra a homologação anterior ao fluxo de adesão por loja. O [guia da entrega](../README.md) descreve a versão atual do portal e do Android.

## Implementação e evidências

| Item | Feito | Como testei ou limite da prova |
|---|---|---|
| Segredos e empacotamento | Sim | Conferência de histórico e conteúdo do ZIP do GitHub. O scanner identificou apenas a configuração pública Firebase na inspeção do ZIP histórico. Varredura de segredos na árvore de entrega. Inspeção de docker history e das camadas das três imagens de aplicação testadas, procurando o .env e os quatro valores vazados. Sem configuração, a interpolação do Compose falhou com instrução para preencher o .env. |
| Pagamento e quotas | Sim | No Chromium pelo Nginx, contratação Silver, estado de espera, QR fictício, resgate recusado, confirmação, repetição da confirmação e resgate com saldo final de 1. Na suíte Java, troca para Gold sem zerar uso, renovação repetida, atraso, bloqueio, regularização, cancelamento e proteção contra simulação em prod sem autorização explícita. |
| Review 1 · loja recusada | Sim | Criei uma loja, recusei com motivo, corrigi o endereço, reenviei, conferi a fila, aprovei e consultei o mapa público pelo Nginx. |
| Review 2 · geocodificação | Sim | POST sem login retornou 401 pelo Nginx. O código limita por usuário e preserva o controle de frequência do Nominatim. Serviço externo e janela de uma hora não foram exercitados de ponta a ponta. |
| Review 3 · e-mail verificado | Sim | Conferência do uso da claim e registro explícito da decisão pendente em docs/SEGREDOS.md. |
| Review 4 · conflito de cadastro | Sim | A gravação usa saveAndFlush e traduz a violação de integridade em 409. Compilado pela suíte Java. Não forcei duas criações simultâneas do mesmo e-mail. |
| Review 5 · scripts e CSP | Sim | Scripts externos nas duas páginas, biblioteca QR local e CSP sem hashes de scripts. No Chromium o portal carregou o controle de assinatura e renderizou o QR. |
| Review 6 · testes no build | Sim | Maven package passou com Java 21 e PostGIS. O estágio Maven pode ser executado como contêiner de teste com um arquivo de ambiente privado. Esse comando requer um PostgreSQL/PostGIS de teste acessível ao contêiner. |
| Review 7 · corte do mapa | Sim | Consulta lê até 501 linhas, publica o cabeçalho de corte e entrega até 500. Portal lê o cabeçalho. Inseri 501 lojas fictícias em um banco de demonstração, conferi os 500 itens e o cabeçalho pela API e o aviso visível no Chromium. Removi os registros do ensaio. |
| Review 8 · códigos de erro | Sim | Revisão dos erros de negócio em mapa, geocodificação e decisão administrativa. O filtro de segurança continua podendo responder 401 sem corpo. |
| Review 9 · concorrência e acesso | Sim | PostgreSQL real: mesmo código simultâneo, duas tentativas na última cota e cancelamento duplo. Pelo Nginx: tutor em rota de loja/admin recebeu 403, loja pendente recebeu 403, pet de outra conta recebeu 404. Comparei as chaves do JSON do mapa com a lista pública permitida. |
| Chatbot | Sim | Seis testes pytest cobriram FAQ sem modelo, pedido de dados alheios como visitante, token recusado, limites por IP e dia, falta de chave, consentimento, falha do provedor, exportação, limpeza e retenção. Pelo Nginx, FAQ como visitante, tutor e lojista. No Chromium, HTML de resposta controlada ficou como texto e CHATBOT_ENABLED=false escondeu o widget. |
| LGPD | Sim | Cadastro com versão, aceite administrativo, exportação com pet, pagamento e conversa. Inserção de uma memória de prova no SQLite e conferência pelo endpoint. Após DELETE, GET /me passou a 404, a memória sumiu do SQLite e a loja excluída saiu do mapa. Exclusão no Firebase real e revisão jurídica permanecem pendentes. |
| Mobile e contas de demonstração | Sim, integração e seed | As chamadas autenticadas de perfil, cotas e resgate passaram com identidades assinadas de teste. O seed opcional cria dois perfis a partir dos UIDs e e-mails da equipe somente em dev. As contas externas e o teste Postman com token emitido pelo Firebase real não foram realizados. |
| Contêineres e backups | Sim, com adaptação local | Em volumes novos: banco, API, chat e portal saudáveis, somente 127.0.0.1:3000 publicado. Dump/restore em banco separado, com a mesma contagem de planos e migrações. Backup online e restauração do SQLite com integrity_check; segunda restauração no mesmo destino recusada. |

## Limites da homologação

A execução final de Maven registrou **17 testes aprovados**, e a execução de pytest registrou **6 aprovados**. A prova de navegador usou Chromium, Nginx, a API Java e o chat reais. O SDK de login foi substituído no navegador e o servidor de teste validou tokens assinados localmente. Não há decoder de homologação no código de produção entregue. A resposta HTML usada para testar a renderização foi controlada no navegador.

O build multiestágio da API esgotou o disco do Docker com driver VFS. Para verificar o Compose, empacotei o JAR construído pelo Maven com Java 21 sobre os arquivos da imagem Temurin JRE. A base PostGIS também foi reempacotada em uma camada para caber no disco. O chat foi construído usando o certificado do proxy como segredo temporário. As provas de saúde e inspeção de camadas se referem a essas imagens de homologação. O utilitário de backup SQLite entregue foi executado contra o contêiner pelo interpretador Python. Recomenda-se repetir o build padrão em outra máquina antes da banca.

Não verificado com a rede real: autenticação e exclusão de usuário no Firebase, geração de resposta pela Groq, geocodificação Nominatim e infraestrutura AWS. O script SSM não foi executado contra a conta da equipe. A simulação desligada teve verificação da configuração Java; o clique e o HTTP com a flag de pagamento desligada não foram exercitados ponta a ponta. A política jurídica contém campos [PREENCHER].

## Decisões para a demonstração

A renovação usa o aniversário mensal da ativação no fuso de São Paulo, ajustado para o último dia quando necessário. As cotas seguem o mês calendário e o uso acompanha o tutor mesmo após a troca de plano. A primeira cobrança libera a assinatura após pagamento; na renovação há três dias para regularização. Cancelamento imediato sem reembolso e troca sem proporcionalidade são regras provisórias. O teto do chat é 1.000 mensagens por dia por padrão. O visitante usa somente FAQ. O seed mantém o lojista pendente de aprovação.

## Roteiro da homologação anterior

1. Revogue a chave da Groq e troque as três senhas do banco. Siga docs/SEGREDOS.md para atualizar volumes existentes.
2. Na pasta de execução, copie .env.example para .env, preencha as credenciais novas e habilite PAGAMENTO_MODO=simulado e DEMONSTRACAO=true para a banca. Execute docker compose up -d --build --wait e confira docker compose ps.
3. Com contas descartáveis no Firebase de homologação, siga docs/INTEGRACAO_APP_MOBILE.md no Postman. No portal, assine, pague, resgate e confira a cota. Para testar a flag desligada, deixe uma cobrança pendente, mude PAGAMENTO_MODO para desligado, recrie a API, confirme a ausência do botão e o HTTP 403 no POST de simulação.
4. Use a chave nova para uma conversa de teste, exporte os dados e exclua a conta descartável. Confira a exclusão também no console do Firebase. Rode o ensaio de backup do LEIA-ME e complete os dados do controlador, encarregado, prazos e domínio antes de publicar.
