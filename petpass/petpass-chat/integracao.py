# =====================================================
# PetPass - Integração do chatbot com a API do portal
#  - planos reais (GET /v1/planos, público), com cache curto
#  - identidade do visitante (GET /v1/me com o token do Firebase)
#  - assinatura e vouchers reais do tutor (GET /v1/tutor/...)
# O chatbot NÃO guarda assinatura própria: a fonte da verdade é a API.
# =====================================================
import os
import threading
import time

import requests

API_URL = os.environ.get("PETPASS_API_URL", "http://api:8080").rstrip("/")
TIMEOUT = 5

# Valores da migration V1__base.sql. Só são usados se a API estiver fora do ar e ainda não houver cache.
_PLANOS_RESERVA = [
    {"codigo": "SILVER", "nome": "Pet Silver", "precoMensal": 89.90, "vouchersMes": 2, "descontoPct": 10,
     "servicos": [{"nome": "Banho"}, {"nome": "Tosa Higiênica"}]},
    {"codigo": "GOLD", "nome": "Pet Gold", "precoMensal": 119.90, "vouchersMes": 3, "descontoPct": 25,
     "servicos": [{"nome": "Banho"}, {"nome": "Tosa Higiênica"}, {"nome": "Tosa Geral"}]},
    {"codigo": "PLATINUM", "nome": "Pet Platinum", "precoMensal": 179.90, "vouchersMes": 5, "descontoPct": 35,
     "servicos": [{"nome": "Banho"}, {"nome": "Tosa Higiênica"}, {"nome": "Tosa Estilizada"}]},
]

_lock = threading.Lock()


class SessaoInvalida(Exception):
    """O token do Firebase foi recusado pela API (expirado ou de outro projeto)."""


def moeda(valor):
    return "R$ " + f"{float(valor):.2f}".replace(".", ",")


def _get(caminho, token=None):
    cab = {"Authorization": f"Bearer {token}"} if token else {}
    return requests.get(API_URL + caminho, headers=cab, timeout=TIMEOUT)


# ---------------- Planos ----------------
_planos = {"ts": 0.0, "dados": None}


def obter_planos():
    with _lock:
        if _planos["dados"] and time.time() - _planos["ts"] < 300:
            return _planos["dados"]
    try:
        r = _get("/v1/planos")
        lista = r.json() if r.status_code == 200 else None
        if isinstance(lista, list) and lista:
            with _lock:
                _planos.update(ts=time.time(), dados=lista)
            return lista
    except (requests.RequestException, ValueError):
        pass
    return _planos["dados"] or _PLANOS_RESERVA  # API fora: último valor conhecido ou a reserva


def texto_planos():
    linhas = []
    for p in obter_planos():
        servicos = ", ".join(s["nome"] for s in p.get("servicos", []))
        linhas.append(
            f"- {p['nome']} ({moeda(p['precoMensal'])}/mês): {p['vouchersMes']} vouchers por mês; "
            f"serviços: {servicos}; {p['descontoPct']}% de desconto em rações das marcas parceiras."
        )
    return "\n".join(linhas)


def nome_do_plano(codigo):
    for p in obter_planos():
        if p["codigo"] == codigo:
            return p["nome"]
    return str(codigo).title()


# ---------------- Identidade ----------------



def token_da(req):
    cab = req.headers.get("Authorization", "")
    return cab[7:].strip() if cab.lower().startswith("bearer ") else None


def identificar(req):
    """Devolve {id, nome, papel} da pessoa logada, ou None se for visitante.
    Levanta SessaoInvalida quando a API recusa o token. Quem decide papel e status é a API, nunca o navegador."""
    token = token_da(req)
    if not token:
        if req.headers.get("Authorization"): raise SessaoInvalida()
        return None
    try:
        r = _get("/v1/me", token)
    except requests.RequestException:
        raise SessaoInvalida() from None
    if r.status_code == 401:
        raise SessaoInvalida()
    if r.status_code != 200:
        raise SessaoInvalida()
    d = r.json()
    if req.path.startswith("/api/") and req.path != "/api/esquecer" and d.get("termosVigentes") != d.get("termosAceitos"):
        raise SessaoInvalida()
    pessoa = {"id": str(d.get("id")), "nome": d.get("nome") or "", "papel": d.get("papel")}
    return pessoa


def eh_tutor(pessoa):
    return bool(pessoa) and pessoa.get("papel") == "TUTOR"


# ---------------- Conta do tutor (assinatura e vouchers reais) ----------------
_contas = {}


def dados_conta(token, cliente_id, max_idade=0):
    """{'assinatura': dict|None, 'cotas': dict|None} ou None se a API não respondeu.
    max_idade: segundos de cache aceitos (0 = sempre consulta)."""
    with _lock:
        hit = _contas.get(cliente_id)
        if hit and time.time() - hit[0] <= max_idade:
            return hit[1]
    try:
        ra = _get("/v1/tutor/assinatura", token)
        if ra.status_code == 401:
            raise SessaoInvalida()
        if ra.status_code not in (200, 404):
            return None
        assinatura = ra.json() if ra.status_code == 200 else None
        cotas = None
        if assinatura:
            rc = _get("/v1/tutor/cotas", token)
            cotas = rc.json() if rc.status_code == 200 else None
    except (requests.RequestException, ValueError):
        return None
    dados = {"assinatura": assinatura, "cotas": cotas}
    with _lock:
        _contas[cliente_id] = (time.time(), dados)
    return dados
