# Assistente do Pet Pass

O widget no portal usa /chat-api/ na mesma origem. O Nginx encaminha ao Flask. O chat valida o Bearer em GET /v1/me, lê planos públicos e consulta a assinatura e as cotas do próprio tutor. Um lojista pode consultar informações gerais. Uma solicitação com token recusado recebe 401. O modelo recebe somente o contexto selecionado pelo servidor e não tem ferramentas para consultar outras contas, alterar pagamentos ou aprovar lojas.

| Função | Comportamento |
|---|---|
| Disponibilidade | CHATBOT_ENABLED=false oculta o widget. Com o serviço ativo e sem chave, o widget informa indisponibilidade. /health continua respondendo. |
| Consentimento | A pessoa escolhe “Aceitar e conversar”. O aceite vale na página e reinicia ao recarregar ou mudar de conta. A interface informa a possibilidade de erro e o caráter pessoal dos lembretes. |
| Visitante | Recebe respostas prontas, sem chamada ao modelo. Algumas perguntas de pessoas logadas também recebem respostas prontas. Experimente “Quais são os planos?”. |
| Limites | /start e /chat compartilham 10 requisições por IP por minuto e 120 por minuto por processo. /chat também debita uma mensagem do teto global diário antes de responder. CHAT_DAILY_LIMIT vale 1000 por padrão e persiste em SQLite por dia de São Paulo. |
| Memória | Histórico volátil de até 20 mensagens por sessão, removido após duas horas sem uso na limpeza horária. Fatos do pet e lembretes pessoais ficam no SQLite até 90 dias de inatividade, com limpeza horária. |
| Direitos | “Esquecer meus dados no assistente” apaga os dados da conta no chat. Exportação e exclusão em “Meus dados” no Perfil abrangem memória, conversas, lembretes e notificações. O direito funciona também com o chatbot desativado, desde que o serviço esteja acessível. |
| Operação | Um processo gunicorn com oito threads. Reiniciar descarta o histórico volátil. Um backup do volume chat-data conserva a memória persistente. |

No portal atual, o tutor escolhe o plano e a loja e envia um pedido de adesão. O estado inicial é “Aguardando ativação”. A loja ativa o plano em **Solicitações de adesão**, e o tutor acompanha em **Minha assinatura**. Eventual pagamento é combinado com a loja fora do Pet Pass. O Pix fictício é do fluxo legado de demonstração. A FAQ e os prompts do assistente ainda citam regras desse fluxo legado, inclusive quando o tutor já usa adesão por loja.

Nginx sobrescreve o cabeçalho de origem com o endereço da conexão. Para uso atrás de um ALB, configure o módulo realip do Nginx com os CIDRs exatos das sub-redes do balanceador, real_ip_header X-Forwarded-For e real_ip_recursive on. Restrinja a entrada ao grupo do ALB. Sem essa configuração clientes podem compartilhar o limite do balanceador. Não confie em endereços enviados diretamente por navegadores. O serviço chat não publica porta.

Teste local em petpass-chat: instale as dependências de requirements.txt num ambiente virtual, instale pytest nesse ambiente e rode `python -m pytest -q tests`. Os testes usam banco temporário e substituem o provedor. Um teste com a Groq real requer uma chave nova e consentimento.
