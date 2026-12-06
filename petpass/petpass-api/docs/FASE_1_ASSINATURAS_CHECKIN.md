# Fase 1: assinaturas, check-in e resgate

Migração nova: **V5** (roda sozinha ao subir a API). Autenticação igual à atual (Firebase); o papel e o status vêm do banco.

## Endpoints

### Tutor (`TUTOR` ativo)
| Método | Rota | O que faz |
| :-- | :-- | :-- |
| POST | `/v1/tutor/assinaturas` `{planoCodigo}` | Contrata plano (pagamento **simulado**). 201 |
| GET | `/v1/tutor/assinatura` | Assinatura ativa (404 `SUBSCRIPTION_REQUIRED` se não tiver) |
| POST | `/v1/tutor/assinatura/cancelar` | Cancela (política provisória: encerra hoje, sem reembolso) |
| GET | `/v1/tutor/cotas` | Cota do mês: total, usadas, restantes, serviços incluídos |
| POST | `/v1/tutor/check-ins/resgatar` `{codigo}` ou `{token}` | Resgata o voucher (transação única) |
| GET | `/v1/tutor/consumos?mes=2026-11&page=0&size=20` | Histórico |

### Lojista (`LOJISTA` com loja ativa)
| Método | Rota | O que faz |
| :-- | :-- | :-- |
| POST | `/v1/estabelecimento/check-ins` `{servico}` | Gera QR + código de 5 dígitos (vale 2 min). Devolve `token` (para desenhar o QR) e `codigo` |
| GET | `/v1/estabelecimento/check-ins/{id}` | Estado: PENDENTE, CONSUMIDO (com tutor abreviado, plano e cota restante), EXPIRADO, CANCELADO |
| POST | `/v1/estabelecimento/check-ins/{id}/cancelar` | Cancela check-in pendente |
| GET | `/v1/estabelecimento/atendimentos?de&ate&servico&page&size` | Lista paginada (máx. 50 por página) |
| POST | `/v1/estabelecimento/atendimentos/{id}/cancelar` `{motivo}` | Cancela e devolve a cota (uma vez só) |

A integração atual usa `POST /v1/estabelecimento/check-ins` para emissão e `POST /v1/tutor/check-ins/resgatar` para resgate.

## Erros
Formato ProblemDetail (igual ao resto da API): `detail` com a mensagem e **`code`** estável.

| code | HTTP | Quando |
| :-- | :-- | :-- |
| INVALID_CODE | 404 | Código/token inexistente ou mal formado |
| CHECKIN_EXPIRED | 410 | Passou de 2 minutos |
| CHECKIN_CANCELLED | 410 | O lojista cancelou |
| VOUCHER_ALREADY_USED | 409 | Outro tutor já resgatou |
| SUBSCRIPTION_REQUIRED | 422 (resgate) / 404 (consulta) | Sem assinatura ativa |
| SUBSCRIPTION_ALREADY_ACTIVE | 409 | Já tem plano ativo |
| SERVICE_NOT_INCLUDED | 422 | Serviço fora do plano |
| QUOTA_EXHAUSTED | 422 | Cota do mês acabou |
| MERCHANT_NOT_ACTIVE | 422 | Loja ainda não aprovada |
| RATE_LIMITED | 429 | Mais de 10 tentativas de resgate por minuto |
| ATTENDANCE_ALREADY_CANCELLED | 409 | Atendimento já cancelado |

## Decisões técnicas
- **Token do QR** (32 bytes aleatórios, base64url) é guardado só como hash SHA-256; aparece em claro apenas na resposta da geração. O código de 5 dígitos vale só enquanto PENDENTE (índice único parcial).
- **Resgate** trava a sessão e a assinatura do tutor (`SELECT ... FOR UPDATE`), então dois resgates simultâneos não gastam a última cota duas vezes nem usam o mesmo código duas vezes.
- **Repetir o mesmo resgate** (toque duplo do mesmo tutor) devolve o mesmo resultado sem cobrar de novo.
- **Cota** conta só atendimentos `VALIDADO`; cancelar devolve a cota sem contador mutável. Mês calendário em `America/Sao_Paulo`, isolado em `Periodos` (se virar ciclo por assinatura, muda num lugar só).
- **Expiração** é decidida pelo relógio do servidor (`Clock`), com datas em `TIMESTAMPTZ`.
- Preço e cota ficam gravados na assinatura no dia da contratação.

## Pendente de decisão da equipe (implementado de forma provisória e isolada)
1. Cancelamento de assinatura: encerra hoje, sem reembolso. Falta definir se vale até o fim do período.
2. Cota por mês calendário (V2 já era assim) ou por ciclo da assinatura.
3. Valor de repasse por serviço: a coluna `consumos.valor_repasse` existe e fica **nula** até alguém definir o valor.
4. Quais serviços cada loja atende: hoje qualquer loja ativa pode gerar check-in de qualquer serviço do catálogo.

## Limitações conhecidas
- Limite de tentativas em memória (vale para uma instância da API).
- Sem testes de integração com banco (precisariam de Testcontainers, que não está no `pom.xml`). Os testes novos cobrem só a lógica pura (`CodigosTest`, `PeriodosNomesLimiterTest`).
- Troca de plano, aprovação de loja por admin e DELETE de logo/capa ficam para as próximas entregas.

## Como testar à mão (Swagger em `/swagger-ui/index.html` no ambiente de desenvolvimento, ou portal)
1. Tutor: criar conta no Firebase + `POST /v1/me` com papel TUTOR; `POST /v1/tutor/assinaturas {"planoCodigo":"SILVER"}`.
2. Lojista (loja aprovada): `POST /v1/estabelecimento/check-ins {"servico":"BANHO"}`.
3. Tutor: `POST /v1/tutor/check-ins/resgatar {"codigo":"<5 dígitos>"}`; conferir `GET /v1/tutor/cotas` (cai de 2 para 1).
4. Lojista: `GET /v1/estabelecimento/atendimentos` e cancelar o atendimento; a cota do tutor volta.
