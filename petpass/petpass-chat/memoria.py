# =====================================================
# PetPass - Memória do tutor
# ANTES de cada resposta, uma chamada extra ao modelo lê a conversa (já com a mensagem nova) e extrai o que o
# tutor informou: dados do pet e agendamentos combinados. Isso vai para o banco do chat e dali saem os lembretes.
# A "ficha" volta para os agentes junto com os dados REAIS da conta (assinatura e vouchers, vindos da API),
# para que deixem de perguntar o que já sabem. O chat nunca contrata nem altera assinatura: isso é no portal.
# =====================================================
import json
import re
from datetime import datetime

from langchain_core.messages import HumanMessage, SystemMessage

from integracao import moeda, nome_do_plano
from lembretes import (FMT_COMPLETO, FMT_DATA, FMT_DATAHORA, _escrita, agora, banco,
                       executar_lembretes)

# Só estas intenções podem criar memória (evita uma chamada extra à toa)
INTENCOES_COM_MEMORIA = {"AGENDAMENTO", "PLANOS", "SUPORTE"}
PORTES = {"pequeno": "Pequeno", "medio": "Médio", "médio": "Médio", "grande": "Grande"}
DIAS = ["segunda-feira", "terça-feira", "quarta-feira", "quinta-feira",
        "sexta-feira", "sábado", "domingo"]

PROMPT = """
Você extrai dados estruturados de uma conversa de atendimento do PetPass (banho e tosa).
Hoje é <<AGORA>>.

Responda SOMENTE com um JSON válido, sem texto extra, neste formato:
{
  "agendamento": {"acao": "novo|remarcar|cancelar|nenhuma", "pet": null, "servico": "banho|tosa|banho e tosa", "pet_shop": null, "data": "AAAA-MM-DD", "hora": "HH:MM"},
  "pet": {"nome": null, "porte": null}
}

Regras:
- Use só o que o CLIENTE disse ou confirmou. Nunca invente. O que não souber, use null.
- As mensagens do Assistente NÃO são fonte de dados: só vale o que o Cliente afirmou.
- "acao" descreve o que a ÚLTIMA mensagem do cliente fez acontecer. Se ela não muda nada, use "nenhuma".
  Os campos (pet, data, hora...) podem vir de mensagens anteriores, sempre com os valores mais recentes.
- agendamento "novo": só quando já constam pet, serviço, pet shop (nome ou bairro), data e hora.
  "remarcar": o cliente quer outro dia/horário de um agendamento existente (preencha data e hora novas).
  "cancelar": o cliente desistiu do agendamento.
- Converta datas relativas ("amanhã", "sexta", "dia 10") para AAAA-MM-DD a partir de hoje, e horas para HH:MM (24 h).
  Se faltar a hora, use null.
- pet: nome do pet e porte (Pequeno, Médio ou Grande), quando informados.

Dados já conhecidos deste cliente:
<<FICHA>>
"""


def _txt(v):
    return str(v).strip() if v not in (None, "null") else ""


def _datahora(d, h):
    try:
        return datetime.strptime(f"{d} {h}", FMT_DATAHORA)
    except (TypeError, ValueError):
        return None


def _json(texto):
    m = re.search(r"\{.*\}", texto or "", re.DOTALL)
    try:
        return json.loads(m.group(0)) if m else {}
    except json.JSONDecodeError:
        return {}


def _dic(v):
    return v if isinstance(v, dict) else {}


def _fatos(con, cid):
    return {r["chave"]: r["valor"] for r in
            con.execute("SELECT chave, valor FROM memoria WHERE cliente_id = ?", (cid,))}


def _data_br(valor):
    try:
        return datetime.strptime(str(valor)[:10], FMT_DATA).strftime("%d/%m/%Y")
    except ValueError:
        return str(valor)


def _servicos_br(codigos):
    return ", ".join(str(c).replace("_", " ").capitalize() for c in (codigos or []))


# ---------------- Ficha do cliente (memória + conta real -> texto) ----------------
def _linhas_conta(conta):
    if conta.get("indisponivel"):
        return ["- Não consegui consultar a assinatura agora. NÃO informe plano nem vouchers; "
                "peça para tentar de novo em instantes."]
    a, c = conta.get("assinatura"), conta.get("cotas")
    if not a:
        return ["- Assinatura: nenhuma ativa (o tutor ainda não assinou nenhum plano)."]
    plano = nome_do_plano(a.get("planoCodigo"))
    preco = f", {moeda(a['precoMensal'])}/mês" if a.get("precoMensal") is not None else ""
    linhas = [f"- Assinatura {plano} ({a.get('status', 'ATIVA')}) desde {_data_br(a.get('inicio'))}{preco}"]
    if c:
        mes = str(c.get("mesReferencia", ""))[:7]
        mes_br = f"{mes[5:7]}/{mes[:4]}" if len(mes) == 7 else mes
        linhas.append(f"- Vouchers de {mes_br}: usados {c['usadas']} de {c['total']}, restantes {c['restantes']}. "
                      f"Serviços incluídos: {_servicos_br(c.get('servicosIncluidos'))}. "
                      f"A cota é mensal e reinicia no dia 1.")
    return linhas


def ficha_texto(cliente_id, pessoa=None, conta=None, para_agente=False):
    with banco() as con:
        fatos = _fatos(con, cliente_id)
        ags = con.execute("SELECT * FROM agendamentos WHERE cliente_id = ? AND status = 'ativo' "
                          "AND data_hora > ? ORDER BY data_hora LIMIT 5",
                          (cliente_id, agora().strftime(FMT_DATAHORA))).fetchall()
    linhas = []
    if pessoa and pessoa.get("nome"):
        linhas.append(f"- Tutor: {pessoa['nome']}")
    if fatos.get("pet_nome"):
        porte = f" (porte {fatos['pet_porte']})" if fatos.get("pet_porte") else ""
        linhas.append(f"- Pet: {fatos['pet_nome']}{porte}")
    if conta:
        linhas += _linhas_conta(conta)
    for a in ags:
        dt = datetime.strptime(a["data_hora"], FMT_DATAHORA)
        linhas.append(f"- Agendamento combinado no chat: {a['pet']}, {a['servico']}, {dt:%d/%m às %H:%M}, "
                      f"{a['pet_shop']} (o pet shop ainda precisa confirmar o horário)")
    if para_agente:
        linhas.append("- Tutor já identificado pela conta do portal: não peça nome do tutor, CPF nem e-mail.")
        linhas.append("- Você não contrata, troca nem cancela plano pelo chat: isso o tutor faz no portal "
                      "(os botões aparecem abaixo da sua resposta).")
    return "\n".join(linhas)


def ficha_do_cliente(cliente_id, pessoa, conta):
    """Mensagem de sistema com o que se sabe de quem está falando (sempre devolve algo)."""
    if cliente_id:
        texto = ficha_texto(cliente_id, pessoa, conta, para_agente=True)
    elif pessoa:
        texto = (f"- A conta logada é de {str(pessoa.get('papel', '')).lower()}. A consulta de assinatura e de "
                 f"vouchers vale só para tutores.")
    else:
        texto = ("- Visitante: ainda NÃO entrou na conta do portal. Planos e parceiros podem ser explicados. "
                 "Para consultar assinatura e vouchers, ou assinar um plano, ele precisa entrar ou criar conta "
                 "(os botões aparecem abaixo da sua resposta). Não peça CPF nem dados pessoais.")
    return [SystemMessage(content="Contexto de quem está falando. Use e não pergunte de novo; "
                                  "se o cliente corrigir algo, aceite a correção:\n" + texto)]


# ---------------- Gravação ----------------
def _memoria_set(con, cid, chave, valor, ref):
    con.execute(
        "INSERT INTO memoria (cliente_id, chave, valor, atualizado_em) VALUES (?,?,?,?) "
        "ON CONFLICT(cliente_id, chave) DO UPDATE SET valor = excluded.valor, "
        "atualizado_em = excluded.atualizado_em",
        (cid, chave, valor, ref.strftime(FMT_COMPLETO)),
    )


def _salvar_pet(con, cid, pet, ref):
    nome = _txt(pet.get("nome"))[:60]
    if nome:
        _memoria_set(con, cid, "pet_nome", nome, ref)
    porte = PORTES.get(_txt(pet.get("porte")).lower())
    if porte:
        _memoria_set(con, cid, "pet_porte", porte, ref)


def _aplicar_agendamento(con, cid, ag, ref):
    acao = ag.get("acao")
    if acao not in ("novo", "remarcar", "cancelar"):
        return
    dt = _datahora(ag.get("data"), ag.get("hora"))
    pet, servico, loja = _txt(ag.get("pet"))[:60], _txt(ag.get("servico"))[:40], _txt(ag.get("pet_shop"))[:80]

    if acao == "novo":
        if not (pet and servico and loja and dt) or dt <= ref:
            return
        if con.execute("SELECT 1 FROM agendamentos WHERE cliente_id = ? AND lower(pet) = lower(?) "
                       "AND data_hora = ? AND status = 'ativo'",
                       (cid, pet, dt.strftime(FMT_DATAHORA))).fetchone():
            return  # já gravado (a conversa continua sendo relida a cada mensagem)
        con.execute("INSERT INTO agendamentos (cliente_id, pet, servico, pet_shop, data_hora, criado_em) "
                    "VALUES (?,?,?,?,?,?)",
                    (cid, pet, servico, loja, dt.strftime(FMT_DATAHORA), ref.strftime(FMT_COMPLETO)))
        return

    alvo = con.execute(
        "SELECT * FROM agendamentos WHERE cliente_id = ? AND status = 'ativo' AND data_hora > ? "
        "AND (? = '' OR lower(pet) = lower(?)) ORDER BY id DESC LIMIT 1",
        (cid, ref.strftime(FMT_DATAHORA), pet, pet),
    ).fetchone()
    if not alvo:
        return
    if acao == "remarcar":
        if not dt or dt <= ref or dt.strftime(FMT_DATAHORA) == alvo["data_hora"]:
            return
        # criado_em volta a ser "agora": os avisos são recalculados para o novo horário
        con.execute("UPDATE agendamentos SET data_hora = ?, criado_em = ?, lembrete_1 = 0, lembrete_2 = 0 "
                    "WHERE id = ?", (dt.strftime(FMT_DATAHORA), ref.strftime(FMT_COMPLETO), alvo["id"]))
    else:
        con.execute("UPDATE agendamentos SET status = 'cancelado' WHERE id = ?", (alvo["id"],))


# ---------------- Entrada principal ----------------
def atualizar_memoria(llm, cliente_id, pessoa, historico):
    """Roda ANTES da resposta. `historico` já inclui a mensagem nova do cliente."""
    ref = agora()
    conversa = "\n".join(
        f"{'Cliente' if isinstance(m, HumanMessage) else 'Assistente'}: {m.content}"
        for m in historico[-14:] if not isinstance(m, SystemMessage)
    )
    prompt = (PROMPT.replace("<<AGORA>>", f"{DIAS[ref.weekday()]}, {ref:%d/%m/%Y %H:%M}")
                    .replace("<<FICHA>>", ficha_texto(cliente_id, pessoa) or "nenhum"))
    dados = _dic(_json(llm.invoke([SystemMessage(content=prompt), HumanMessage(content=conversa)]).content))

    with _escrita, banco() as con:
        _salvar_pet(con, cliente_id, _dic(dados.get("pet")), ref)
        _aplicar_agendamento(con, cliente_id, _dic(dados.get("agendamento")), ref)
    executar_lembretes()  # confere já, sem esperar o próximo ciclo do agendador


def atualizar_memoria_agora(llm, cliente_id, pessoa, historico):
    """Versão segura: se a extração falhar, o chat continua normalmente."""
    try:
        atualizar_memoria(llm, cliente_id, pessoa, list(historico))
    except Exception:
        print("ERRO AO ATUALIZAR A MEMÓRIA:")
