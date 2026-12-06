# =====================================================
# PetPass - Backend do assistente virtual (Flask)
# Roda como o serviço "chat" do compose. O navegador só fala com o Nginx do portal (/chat-api/...),
# que repassa para cá. Quem está falando é identificado pelo token do Firebase, conferido na API do PetPass.
# =====================================================
from pathlib import Path
from flask import g
import os
import re
import threading
import time

from flask import Flask, jsonify, request
from langchain_core.messages import AIMessage, HumanMessage
from langchain_core.output_parsers import StrOutputParser
from langchain_core.prompts import ChatPromptTemplate, MessagesPlaceholder
from langchain_groq import ChatGroq

from integracao import SessaoInvalida, dados_conta, eh_tutor, identificar, texto_planos, token_da
from lembretes import init_lembretes, banco, _escrita, agora
from memoria import INTENCOES_COM_MEMORIA, atualizar_memoria_agora, ficha_do_cliente

# -----------------------------------------------------
# 1. Modelo (a chave fica em variável de ambiente; sem ela o chat responde "indisponível" e o resto do site segue)
# -----------------------------------------------------
ID_MODELO = os.environ.get("GROQ_MODEL", "openai/gpt-oss-120b")
TEMPERATURA = 0.3
_llm = None
ENABLED = os.getenv("CHATBOT_ENABLED", "true").lower() == "true"
arquivo_chave = os.getenv("GROQ_API_KEY_FILE")
GROQ_KEY = Path(arquivo_chave).read_text().strip() if arquivo_chave else os.getenv("GROQ_API_KEY")
TETO = int(os.getenv("CHAT_DAILY_LIMIT", "1000"))
REGRAS = ("O Pix é fictício. Assinar gera uma cobrança. A confirmação pelo servidor libera 2, 3 ou 5 vouchers. "
          "A renovação mensal tem três dias para pagamento. Em atraso, o resgate fica bloqueado até regularizar. "
          "Trocar mantém o uso do mês e muda o preço na próxima renovação. Cancelar é imediato, sem reembolso. "
          "O repasse aos lojistas ainda não foi definido.")


class AssistenteIndisponivel(Exception):
    pass


def obter_llm():
    global _llm
    if _llm is None:
        if not GROQ_KEY:
            raise AssistenteIndisponivel()
        _llm = ChatGroq(api_key=GROQ_KEY, model=ID_MODELO, temperature=TEMPERATURA, max_retries=2, timeout=45)
    return _llm


# -----------------------------------------------------
# 2. Prompts. Os planos NÃO ficam escritos aqui: vêm da API (<<PLANOS>>), para nunca divergir do site.
# -----------------------------------------------------
PROMPT_CLASSIFICADOR = """
Você é responsável por identificar a intenção do cliente do PetPass (Hub de Pet Shops e Banho/Tosa).
Classifique a mensagem do usuário em apenas UMA categoria:

PLANOS: planos de assinatura (Silver, Gold e Platinum), valores, benefícios, descontos, como assinar.
AGENDAMENTO: combinar, marcar ou remarcar banho, tosa ou serviços estéticos.
PARCEIROS: encontrar pet shops credenciados, localizações, ou lojista que quer cadastrar seu pet shop.
SUPORTE: vouchers restantes do mês, assinatura atual, trocar ou cancelar plano, problemas com a assinatura.
OUTROS: não identificado ou saudações genéricas.

IMPORTANTE:
- Use o histórico para entender mensagens curtas que continuam o atendimento anterior.
- Os agentes coletam dados; as respostas do usuário fazem parte do atendimento.

Responda SOMENTE com uma destas palavras: PLANOS, AGENDAMENTO, PARCEIROS, SUPORTE, OUTROS
"""

PROMPTS_AGENTES = {
    "PLANOS": """
Você é o agente de PLANOS do PetPass.
Apresente e tire dúvidas sobre os planos de assinatura mensal. Planos atuais (use SOMENTE estes dados):
<<PLANOS>>
Regras:
- Não invente planos, valores, serviços nem benefícios. Se perguntarem algo que não está acima, diga que não tem essa informação.
- Os vouchers são usados nos pet shops parceiros, no check-in feito com a loja.
- Para ajudar a escolher, você pode perguntar o porte do pet e a frequência de banho/tosa, UMA pergunta por vez.
- Quem quer assinar conclui a contratação no portal, na tela Planos (os botões aparecem abaixo da sua resposta).
  Você orienta e não contrata nada pelo chat.
""",
    "AGENDAMENTO": """
Você é o agente de AGENDAMENTO do PetPass.
Ajude o tutor a combinar banho e tosa em um pet shop parceiro.
Dados necessários: nome e porte do pet (se ainda não constarem no contexto); serviço (Banho, Tosa, Banho e Tosa);
pet shop parceiro ou bairro preferido; dia e horário desejados.
Regras:
- Pergunte apenas os dados faltantes, UMA pergunta por vez.
- Seja transparente: o PetPass guarda o que foi combinado e manda lembretes por aqui, mas AINDA NÃO envia o pedido ao pet shop.
  Diga que o tutor precisa confirmar o horário diretamente com a loja. Nunca diga que está "agendado" ou "confirmado".
- Para escolher a loja, o mapa de parceiros do portal mostra as lojas aprovadas.
- Ao final, apresente um resumo completo do que foi combinado.
""",
    "PARCEIROS": """
Você é o agente de REDE PARCEIRA do PetPass.
Ajude tutores a encontrar pet shops parceiros e oriente lojistas que queiram se cadastrar.
Regras:
- Os parceiros aprovados aparecem no mapa de parceiros do portal (botão abaixo da sua resposta).
  Você não tem a lista de lojas: nunca invente nomes, endereços nem quantidades.
- Lojista que quer parceria cadastra a loja no portal; a loja fica em análise até a aprovação da equipe.
  Destaque que o PetPass ajuda a reduzir horários ociosos na semana.
- Faça UMA pergunta por vez, só se ajudar (por exemplo: "Você é tutor ou lojista?").
""",
    "SUPORTE": """
Você é o agente de SUPORTE E GESTÃO DE ASSINATURA do PetPass.
Ajude o tutor a consultar o plano e os vouchers do mês e a entender como assinar, trocar ou cancelar.
O contexto de quem está falando vem no histórico e é a verdade. Planos existentes (use SOMENTE estes dados):
<<PLANOS>>
Regras:
- Informe plano e vouchers usados/restantes SOMENTE com os números do contexto. NUNCA invente plano, saldo, valores ou datas.
- Visitante que ainda não entrou: explique que precisa entrar na conta para consultar a assinatura.
- Sem assinatura ativa: diga isso e explique que ele pode assinar na tela Planos do portal.
- Trocar de plano ou cancelar: o tutor faz no portal, em Planos ou Minha assinatura. A troca vale na hora e o limite do plano novo
  considera o que já foi usado no mês. Cancelar encerra o contrato e mantém os usos já feitos no mês.
  Você não altera nada pelo chat e nunca diga que algo foi "registrado" ou "alterado".
- Explique as regras de cobrança simulada do contexto.
- Faça no máximo UMA pergunta por vez.
""",
    "OUTROS": """
Você é o assistente geral do PetPass (Hub de Pet Shops e Banho/Tosa).
A mensagem não se encaixou nos serviços específicos. Explique educadamente que pode ajudar com:
- Planos de Assinatura (Silver, Gold e Platinum);
- Combinar banho e tosa em pet shops parceiros;
- Encontrar Pet Shops Parceiros ou orientar o cadastro de um pet shop;
- Suporte ao assinante e vouchers do mês.
Faça uma pergunta simples e gentil para entender como ajudar.
""",
}


def montar_chain(system_prompt):
    texto = (system_prompt + "\n" + REGRAS + "\nUse apenas dados da pessoa atual e conteúdo público.").replace("<<PLANOS>>", texto_planos())
    texto = texto.replace("{", "{{").replace("}", "}}")  # o template não pode confundir chaves do texto com variáveis
    prompt = ChatPromptTemplate.from_messages([
        ("system", texto),
        MessagesPlaceholder(variable_name="chat_history"),
        ("human", "{pergunta}"),
    ])
    return prompt | obter_llm() | StrOutputParser()


# -----------------------------------------------------
# 3. FAQ (respostas prontas), em Markdown simples (**negrito**); o widget converte para HTML de forma segura.
# -----------------------------------------------------
def _faq():
    planos = texto_planos().replace("- ", "• ")
    return {
        "como funciona o pagamento?": ("PLANOS", REGRAS),
        "como funcionam os planos de assinatura?": (
            "PLANOS",
            "🐾 **Como funcionam os planos de assinatura do PetPass:**\n\n"
            "É uma assinatura mensal, com vouchers para usar nos pet shops parceiros:\n" + planos + "\n\n"
            "Quer ajuda para escolher o plano do seu pet?"),
        "quais são os planos?": ("PLANOS", "Estes são os planos do PetPass:\n" + planos),
        "como agendar um banho?": (
            "AGENDAMENTO",
            "Me diga o **nome do seu pet**, o **porte**, o **serviço**, a **data/horário** e o **pet shop** "
            "de sua preferência. Eu guardo o combinado e te lembro por aqui, mas o horário precisa ser "
            "confirmado diretamente com a loja."),
        "quais são os pet shops parceiros?": (
            "PARCEIROS",
            "Os pet shops parceiros aprovados aparecem no **mapa de parceiros** do portal. "
            "Use o botão abaixo para abrir."),
    }


def buscar_resposta_pronta(pergunta):
    limpa = re.sub(r"\s+", " ", pergunta.strip().lower())
    for chave, (intencao, resposta) in _faq().items():
        if limpa == chave or limpa.rstrip("?") == chave.rstrip("?"):
            return intencao, resposta
    return None, None


EMOJI_RE = re.compile(
    r"^[\U00010000-\U0010ffff\u2600-\u27ff\u2300-\u23ff\u2b00-\u2bff\u2000-\u200f]+$",
    flags=re.UNICODE,
)


def contem_apenas_emojis(texto):
    sem_espacos = re.sub(r"\s+", "", texto.strip())
    return bool(sem_espacos) and bool(EMOJI_RE.match(sem_espacos))


def acoes_para(intencao, pessoa):
    """Botões que o widget mostra sob a resposta (o widget só aceita estes destinos)."""
    if intencao in ("PLANOS", "SUPORTE"):
        if eh_tutor(pessoa):
            return [{"rotulo": "Ver planos", "hash": "planos-tutor"},
                    {"rotulo": "Minha assinatura", "hash": "minha-assinatura"}]
        if pessoa is None:
            return [{"rotulo": "Entrar", "hash": "login"}, {"rotulo": "Criar conta", "hash": "cadastro"}]
    if intencao in ("PARCEIROS", "AGENDAMENTO"):
        botoes = [{"rotulo": "Mapa de parceiros", "hash": "mapa"}]
        if intencao == "PARCEIROS" and pessoa is None:
            botoes.append({"rotulo": "Cadastrar minha loja", "hash": "cadastro"})
        return botoes
    return []


# -----------------------------------------------------
# 4. Histórico por sessão (em memória: some se o serviço reiniciar). A chave inclui quem está logado,
#    então uma conversa nunca vaza para outra conta.
# -----------------------------------------------------
LIMITE_HISTORICO = 20      # mensagens guardadas por sessão
MAX_SESSOES = 2000
_historicos = {}           # chave -> {"msgs": [...], "uso": timestamp}
_trava = threading.Lock()


def boas_vindas(pessoa):
    primeiro = (pessoa or {}).get("nome", "").split(" ")[0] if eh_tutor(pessoa) else ""
    saudacao = f"Olá, {primeiro}!" if primeiro else "Olá!"
    return f"{saudacao} Sou o assistente virtual do PetPass 🐾. Como posso ajudar seu pet hoje?"


def chave_sessao(cliente_id, session_id):
    return f"{cliente_id or 'anon'}:{session_id}"


def obter_historico(chave, pessoa=None):
    with _trava:
        if len(_historicos) > MAX_SESSOES:
            limite = time.time() - 2 * 3600
            for k in [k for k, v in _historicos.items() if v["uso"] < limite]:
                del _historicos[k]
            if len(_historicos) > MAX_SESSOES:  # ainda cheio: descarta as mais antigas
                for k in sorted(_historicos, key=lambda k: _historicos[k]["uso"])[: MAX_SESSOES // 10]:
                    del _historicos[k]
        h = _historicos.setdefault(chave, {"msgs": [AIMessage(content=boas_vindas(pessoa))], "uso": 0})
        h["uso"] = time.time()
        return h["msgs"]


def registrar(chave, pergunta, resposta):
    h = obter_historico(chave)
    h.append(HumanMessage(content=pergunta))
    h.append(AIMessage(content=resposta))
    if len(h) > LIMITE_HISTORICO:
        del h[: len(h) - LIMITE_HISTORICO]


# -----------------------------------------------------
# 5. Limite de uso: o endpoint é público e cada mensagem chama o modelo até 3 vezes.
# -----------------------------------------------------
_usos = {}
_trava_usos = threading.Lock()


def limite_excedido(chave, maximo=10, janela=60, maximo_global=120):
    agora = time.time()
    with _trava_usos:
        if len(_usos) > 5000:
            for k in [k for k, v in _usos.items() if not v or agora - v[-1] > janela]:
                del _usos[k]
        for k in (chave, "__global__"):
            _usos[k] = [t for t in _usos.get(k, []) if agora - t < janela]
        if len(_usos[chave]) >= maximo or len(_usos["__global__"]) >= maximo_global:
            return True
        _usos[chave].append(agora)
        _usos["__global__"].append(agora)
    return False


# -----------------------------------------------------
# 6. API (o Nginx do portal expõe estas rotas em /chat-api/...)
# -----------------------------------------------------
app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 16 * 1024


# O processo único do gunicorn serializa operações da mesma conta, inclusive
# exclusão e respostas que ainda estão aguardando a Groq.
_encerrando = {}
_travas_conta = [threading.RLock() for _ in range(64)]
TABELAS = ("memoria", "agendamentos", "notificacoes")


def apagar(cid):
    with _escrita, banco() as con:
        for tabela in (*TABELAS, "atividade"):
            con.execute(f"DELETE FROM {tabela} WHERE cliente_id=?", (cid,))
    with _trava:
        for chave in list(_historicos):
            if chave.startswith(cid + ":"):
                del _historicos[chave]
    from integracao import _contas, _lock
    with _lock:
        _contas.pop(cid, None)


def expirar():
    for cid, fim in list(_encerrando.items()):
        if fim < time.time():
            _encerrando.pop(cid,None)
    with banco() as con:
        ids = [r[0] for r in con.execute("SELECT cliente_id FROM atividade WHERE uso < datetime('now','-90 days')")]
    for cid in ids:
        with _travas_conta[hash(cid) % len(_travas_conta)], banco() as con:
            if con.execute("SELECT 1 FROM atividade WHERE cliente_id=? AND uso < datetime('now','-90 days')", (cid,)).fetchone():
                apagar(cid)
    with _trava:
        for chave in list(_historicos):
            if _historicos[chave]["uso"] < time.time() - 2 * 3600:
                del _historicos[chave]


@app.get("/api/config")
def configuracao():
    return jsonify(habilitado=ENABLED, disponivel=bool(GROQ_KEY) and ENABLED)


@app.before_request
def proteger():
    if request.path in ("/health", "/api/config"):
        return
    privado = request.path in ("/interno/dados", "/interno/encerrar", "/api/esquecer")
    if not privado and (not ENABLED or not GROQ_KEY):
        return jsonify(erro="Assistente indisponível."), 503
    if request.path in ("/api/chat", "/api/start"):
        # Nginx sobrescreve este cabeçalho e é o único ingresso público.
        ip = request.headers.get("X-Forwarded-For", request.remote_addr)
        if limite_excedido("ip:" + ip):
            return jsonify(erro="Limite por IP atingido."), 429
    try:
        pessoa = identificar(request)
        if pessoa:
            trava = _travas_conta[hash(pessoa["id"]) % len(_travas_conta)]
            trava.acquire()
            g.trava = trava
            if _encerrando.get(pessoa["id"],0) > time.time() and request.path != "/interno/encerrar":
                return _sessao_expirada()
            # A identidade pode ter sido excluída enquanto esta requisição esperava.
            pessoa = identificar(request)
        g.pessoa = pessoa
    except SessaoInvalida:
        return _sessao_expirada()
    if privado and not pessoa:
        return _sessao_expirada()
    if not privado and request.path.startswith("/api/"):
        if request.headers.get("X-Chat-Consentimento") != "1":
            return jsonify(erro="Aceite o envio de mensagens para usar o assistente."), 403
        if pessoa:
            with _escrita, banco() as con:
                con.execute("INSERT OR REPLACE INTO atividade VALUES (?,CURRENT_TIMESTAMP)", (pessoa["id"],))


@app.teardown_request
def liberar(_erro):
    trava = g.pop("trava", None)
    if trava:
        trava.release()


@app.get("/interno/dados")
def exportar():
    cid = g.pessoa["id"]
    with banco() as con:
        dados = {t: [dict(r) for r in con.execute(f"SELECT * FROM {t} WHERE cliente_id=?", (cid,))] for t in TABELAS}
    with _trava:
        dados["conversas"] = [[{"autor":m.type,"texto":m.content} for m in h["msgs"]]
                              for chave,h in _historicos.items() if chave.startswith(cid + ":")]
    return jsonify(dados)


@app.post("/api/esquecer")
@app.delete("/interno/encerrar")
def esquecer():
    if request.path == "/interno/encerrar":
        _encerrando[g.pessoa["id"]] = time.time() + 300
    apagar(g.pessoa["id"])
    return jsonify(ok=True)


def teto_atingido():
    dia = agora().date().isoformat()
    with _escrita, banco() as con:
        con.execute("DELETE FROM limite_diario WHERE dia<>?", (dia,))
        con.execute("INSERT OR IGNORE INTO limite_diario VALUES (?,0)", (dia,))
        return con.execute("UPDATE limite_diario SET total=total+1 WHERE dia=? AND total<?",
                           (dia,TETO)).rowcount == 0


@app.after_request
def sem_cache(resp):
    resp.headers["Cache-Control"] = "no-store"
    return resp


@app.get("/health")
def saude():
    return jsonify(status="ok")


def _sessao_expirada():
    return jsonify(erro="sessao_expirada"), 401


@app.post("/api/start")
def start():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("session_id", "")).strip()[:64]
    if not session_id:
        return jsonify(erro="session_id obrigatório"), 400
    pessoa = g.pessoa
    cliente_id = pessoa["id"] if eh_tutor(pessoa) else None
    if pessoa:
        obter_historico(chave_sessao(pessoa["id"], session_id), pessoa)
    return jsonify(resposta=boas_vindas(pessoa), tutor=bool(cliente_id))


@app.post("/api/chat")
def chat():
    data = request.get_json(silent=True) or {}
    session_id = str(data.get("session_id", "")).strip()[:64]
    pergunta = str(data.get("message", "")).strip()
    if not session_id or not pergunta:
        return jsonify(erro="session_id e message são obrigatórios"), 400
    if len(pergunta) > 1000:
        return jsonify(erro="Mensagem muito longa."), 400

    pessoa = g.pessoa
    cliente_id = pessoa["id"] if eh_tutor(pessoa) else None  # o id vem da API, nunca do navegador

    if teto_atingido():
        return jsonify(erro="Muitas mensagens em pouco tempo. Aguarde um instante e tente de novo."), 429
    if contem_apenas_emojis(pergunta):
        return jsonify(agente=None, resposta="Desculpe, não sei lidar com esse tipo de conteúdo.", acoes=[])

    if not pessoa:
        intencao, resposta = buscar_resposta_pronta(pergunta)
        return jsonify(agente=intencao, resposta=resposta or
                       "Pergunte: quais são os planos? Como funciona o pagamento? Quais são os pet shops parceiros?",
                       acoes=acoes_para(intencao, pessoa))
    chave = chave_sessao(pessoa["id"], session_id)
    historico = obter_historico(chave, pessoa)

    intencao, resposta = buscar_resposta_pronta(pergunta)
    if resposta:
        registrar(chave, pergunta, resposta)
        return jsonify(agente=intencao, resposta=resposta, acoes=acoes_para(intencao, pessoa))

    try:
        llm = obter_llm()
        intencao = montar_chain(PROMPT_CLASSIFICADOR).invoke(
            {"pergunta": pergunta, "chat_history": historico}
        ).strip().upper()
        if intencao not in PROMPTS_AGENTES:
            intencao = "OUTROS"

        # Memória (ANTES de responder): grava o que o tutor informou, para o agente já enxergar o dado novo.
        if cliente_id and intencao in INTENCOES_COM_MEMORIA:
            atualizar_memoria_agora(llm, cliente_id, pessoa, historico + [HumanMessage(content=pergunta)])

        # Assinatura e vouchers: sempre os dados reais da API, consultados na hora.
        conta = None
        if cliente_id and intencao in ("PLANOS", "SUPORTE"):
            conta = dados_conta(token_da(request), cliente_id) or {"indisponivel": True}

        ficha = ficha_do_cliente(cliente_id, pessoa, conta)
        resposta = montar_chain(PROMPTS_AGENTES[intencao]).invoke(
            {"pergunta": pergunta, "chat_history": ficha + historico}
        )
        registrar(chave, pergunta, resposta)
        return jsonify(agente=intencao, resposta=resposta, acoes=acoes_para(intencao, pessoa))
    except AssistenteIndisponivel:
        return jsonify(erro="O assistente está indisponível no momento."), 503
    except SessaoInvalida:
        return _sessao_expirada()
    except Exception:
        # O detalhe técnico fica no log do servidor; o visitante recebe só uma mensagem genérica.
        print("ERRO AO PROCESSAR COM A IA:")
        return jsonify(erro="Não consegui processar agora. Tente novamente em instantes."), 503


# -----------------------------------------------------
# 7. Lembretes automáticos (agendamentos combinados no chat, vouchers do mês)
# -----------------------------------------------------
def registrar_lembrete_no_historico(cliente_id, session_id, texto):
    # Assim o agente "sabe" do lembrete se o cliente responder a ele
    obter_historico(chave_sessao(cliente_id, session_id)).append(AIMessage(content=texto))


init_lembretes(app, registrar_lembrete_no_historico)
from lembretes import _agendador
expirar()
_agendador.add_job(expirar, "interval", hours=1, id="retencao")


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5000)), debug=False)
