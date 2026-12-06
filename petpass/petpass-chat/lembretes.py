# =====================================================
# PetPass - Lembretes e notificações do chat
#  - agendamentos combinados na conversa: aviso 24 h e 2 h antes (agendador em segundo plano)
#  - vouchers do mês: aviso na última semana do mês, calculado com os dados REAIS da API
# O cliente é sempre o tutor identificado pelo token do Firebase (nunca um id vindo do navegador).
# =====================================================
import os
import sqlite3
import threading
from contextlib import contextmanager
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from apscheduler.schedulers.background import BackgroundScheduler
from flask import Blueprint, g, jsonify, request

from integracao import SessaoInvalida, dados_conta, eh_tutor, identificar, nome_do_plano, token_da

DB_PATH = os.environ.get(
    "PETPASS_DB",
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "petpass.db"),
)

# (as variáveis de ambiente servem para testar com prazos curtos)
ANTECEDENCIA_AG_1_MIN = int(os.environ.get("LEMBRETE_AG_1_MIN", 24 * 60))
ANTECEDENCIA_AG_2_MIN = int(os.environ.get("LEMBRETE_AG_2_MIN", 2 * 60))
DIAS_ANTES_FIM_DO_MES = int(os.environ.get("LEMBRETE_VOUCHERS_DIAS", 7))
INTERVALO_MIN = int(os.environ.get("LEMBRETES_INTERVALO_MIN", 1))

FUSO = ZoneInfo("America/Sao_Paulo")  # mesmo fuso em que a API conta a cota do mês
FMT_DATAHORA = "%Y-%m-%d %H:%M"
FMT_DATA = "%Y-%m-%d"
FMT_COMPLETO = "%Y-%m-%d %H:%M:%S"

bp = Blueprint("lembretes", __name__)
_registrar_historico = None
_agendador = None
_escrita = threading.Lock()


def agora():
    """Hora de São Paulo, sem fuso embutido (é como os horários ficam gravados no banco)."""
    return datetime.now(FUSO).replace(tzinfo=None)


@contextmanager
def banco():
    con = sqlite3.connect(DB_PATH, timeout=10)
    con.row_factory = sqlite3.Row
    try:
        yield con
        con.commit()
    finally:
        con.close()


def criar_tabelas():
    with banco() as con:
        con.executescript(
            """
            CREATE TABLE IF NOT EXISTS atividade (cliente_id TEXT PRIMARY KEY, uso TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS limite_diario (dia TEXT PRIMARY KEY, total INTEGER NOT NULL);
            CREATE TABLE IF NOT EXISTS memoria (
                cliente_id TEXT NOT NULL,
                chave TEXT NOT NULL,
                valor TEXT NOT NULL,
                atualizado_em TEXT NOT NULL,
                PRIMARY KEY (cliente_id, chave)
            );
            CREATE TABLE IF NOT EXISTS agendamentos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                cliente_id TEXT NOT NULL,
                pet TEXT NOT NULL,
                servico TEXT NOT NULL,
                pet_shop TEXT NOT NULL,
                data_hora TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'ativo',
                criado_em TEXT NOT NULL,
                lembrete_1 INTEGER NOT NULL DEFAULT 0,
                lembrete_2 INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS notificacoes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                cliente_id TEXT NOT NULL,
                tipo TEXT NOT NULL,
                texto TEXT NOT NULL,
                criada_em TEXT NOT NULL,
                lida INTEGER NOT NULL DEFAULT 0
            );
            INSERT OR IGNORE INTO atividade
            SELECT cliente_id, max(uso) FROM (
                SELECT cliente_id, atualizado_em AS uso FROM memoria UNION ALL
                SELECT cliente_id, criado_em FROM agendamentos UNION ALL
                SELECT cliente_id, criada_em FROM notificacoes
            ) GROUP BY cliente_id;
            """
        )


def _notificar(con, cliente_id, tipo, texto):
    con.execute(
        "INSERT INTO notificacoes (cliente_id, tipo, texto, criada_em) VALUES (?,?,?,?)",
        (cliente_id, tipo, texto, agora().strftime(FMT_COMPLETO)),
    )
    # Ponto de extensão: aqui também dá para enviar e-mail, WhatsApp ou push.


def _quando(dt, hoje):
    dias = (dt.date() - hoje).days
    if dias == 0:
        return "hoje"
    if dias == 1:
        return "amanhã"
    return dt.strftime("%d/%m")


# ---------------- Regras de disparo ----------------
def _lembretes_agendamento(con, ref):
    hoje = ref.date()
    ags = con.execute(
        "SELECT * FROM agendamentos WHERE status = 'ativo' AND data_hora > ?",
        (ref.strftime(FMT_DATAHORA),),
    ).fetchall()
    for a in ags:
        dt = datetime.strptime(a["data_hora"], FMT_DATAHORA)
        criado = datetime.strptime(a["criado_em"], FMT_COMPLETO)
        quando = f"{_quando(dt, hoje)} às {dt:%H:%M}"
        avisos = (
            ("lembrete_1", ANTECEDENCIA_AG_1_MIN,
             f"🐾 Você combinou {a['servico']} para **{a['pet']}**: **{quando}**, no **{a['pet_shop']}**. "
             f"Lembre-se de confirmar o horário direto com o pet shop. Precisa remarcar? É só me avisar!"),
            ("lembrete_2", ANTECEDENCIA_AG_2_MIN,
             f"⏰ Falta pouco! {a['servico']} do(a) **{a['pet']}**: **{quando}**, no **{a['pet_shop']}**."),
        )
        for campo, minutos, texto in avisos:
            marco = dt - timedelta(minutes=minutos)
            if a[campo] == 0 and ref >= marco:
                # Só avisa se o agendamento já existia nesse momento (marcou "para amanhã" às 20h: só o aviso de 2 h)
                if criado <= marco:
                    _notificar(con, a["cliente_id"], "agendamento", texto)
                con.execute(f"UPDATE agendamentos SET {campo} = 1 WHERE id = ?", (a["id"],))


def _lembrete_vouchers(con, cliente_id, conta, ref):
    """Última semana do mês e ainda sobram vouchers: avisa uma vez por mês, com os números reais da API."""
    if not conta or not conta.get("assinatura") or not conta.get("cotas"):
        return
    cotas = conta["cotas"]
    restantes = int(cotas.get("restantes") or 0)
    mes = str(cotas.get("mesReferencia") or "")
    if restantes <= 0 or not mes:
        return
    primeiro_do_proximo = (ref.replace(day=1) + timedelta(days=32)).replace(day=1)
    dias_para_virar = (primeiro_do_proximo.date() - ref.date()).days
    if dias_para_virar > DIAS_ANTES_FIM_DO_MES:
        return
    ja = con.execute("SELECT valor FROM memoria WHERE cliente_id = ? AND chave = 'aviso_vouchers'",
                     (cliente_id,)).fetchone()
    if ja and ja["valor"] == mes:
        return
    plano = nome_do_plano(cotas.get("planoCodigo"))
    nome = "voucher disponível" if restantes == 1 else "vouchers disponíveis"
    _notificar(con, cliente_id, "vouchers",
               f"🛁 Você ainda tem **{restantes} {nome}** no plano **{plano}** este mês. "
               f"A cota reinicia em {primeiro_do_proximo:%d/%m}. Quer ajuda para encontrar um parceiro?")
    con.execute(
        "INSERT INTO memoria (cliente_id, chave, valor, atualizado_em) VALUES (?, 'aviso_vouchers', ?, ?) "
        "ON CONFLICT(cliente_id, chave) DO UPDATE SET valor = excluded.valor, atualizado_em = excluded.atualizado_em",
        (cliente_id, mes, ref.strftime(FMT_COMPLETO)),
    )


def executar_lembretes():
    try:
        with _escrita, banco() as con:
            _lembretes_agendamento(con, agora())
    except Exception:
        print("ERRO NO JOB DE LEMBRETES:")


# ---------------- Rotas ----------------
def _tutor_logado():
    """(pessoa, resposta_de_erro). Visitante e contas que não são de tutor não têm notificações."""
    pessoa = g.pessoa
    return (pessoa if eh_tutor(pessoa) else None), None


@bp.get("/api/notificacoes")
def listar_notificacoes():
    pessoa, erro = _tutor_logado()
    if erro:
        return erro
    if not pessoa:
        return jsonify(nao_lidas=0, notificacoes=[])
    cid = pessoa["id"]
    try:
        conta = dados_conta(token_da(request), cid, max_idade=300)  # consulta a API no máximo a cada 5 min
    except SessaoInvalida:
        return jsonify(erro="sessao_expirada"), 401
    with _escrita, banco() as con:
        _lembrete_vouchers(con, cid, conta, agora())
        rows = con.execute(
            "SELECT id, tipo, texto, criada_em FROM notificacoes WHERE cliente_id = ? AND lida = 0 ORDER BY id",
            (cid,),
        ).fetchall()
    return jsonify(nao_lidas=len(rows), notificacoes=[dict(r) for r in rows])


@bp.post("/api/notificacoes/lidas")
def marcar_lidas():
    pessoa, erro = _tutor_logado()
    if erro:
        return erro
    if not pessoa:
        return jsonify(ok=True)
    data = request.get_json(silent=True) or {}
    try:
        ids = [int(i) for i in (data.get("ids") or [])][:50]
    except (TypeError, ValueError):
        return jsonify(erro="ids devem ser números"), 400
    if not ids:
        return jsonify(ok=True)

    cid = pessoa["id"]
    session_id = str(data.get("session_id", "")).strip()
    marcas = ",".join("?" * len(ids))
    with _escrita, banco() as con:
        rows = con.execute(
            f"SELECT id, texto FROM notificacoes WHERE cliente_id = ? AND lida = 0 AND id IN ({marcas})",
            [cid, *ids],
        ).fetchall()
        con.execute(
            f"UPDATE notificacoes SET lida = 1 WHERE cliente_id = ? AND id IN ({marcas})",
            [cid, *ids],
        )
    # O lembrete entra no histórico da conversa: "quero remarcar" passa a fazer sentido para o agente.
    if session_id and _registrar_historico:
        for r in rows:
            _registrar_historico(cid, session_id, r["texto"])
    return jsonify(ok=True)


def init_lembretes(app, registrar_historico=None):
    global _registrar_historico, _agendador
    _registrar_historico = registrar_historico
    criar_tabelas()
    app.register_blueprint(bp)
    if _agendador is None:
        _agendador = BackgroundScheduler(daemon=True, timezone=FUSO)
        _agendador.add_job(executar_lembretes, "interval", minutes=INTERVALO_MIN,
                           id="lembretes", max_instances=1, coalesce=True)
        _agendador.start()
