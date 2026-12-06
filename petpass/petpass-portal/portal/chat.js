/*
 * Pet Pass: assistente virtual (widget de chat).
 *  - Fala só com o Nginx do portal (/chat-api/...), na mesma origem. O Nginx repassa ao serviço "chat".
 *  - Manda o token do login (Firebase) no cabeçalho Authorization. Quem o chat atende é decidido pela API:
 *    o navegador nunca informa o id do cliente. Visitante sem login conversa normalmente (planos, parceiros).
 *  - Ao entrar ou sair da conta, a conversa recomeça (nada de uma conta aparece na outra).
 *  - Para apontar para outro endereço, defina antes deste script: window.PETPASS_CHAT_URL = "https://...".
 */
(function () {
  "use strict";

  var BASE = String(window.PETPASS_CHAT_URL || "/chat-api").replace(/\/$/, "");
  var DESTINOS = ["login", "cadastro", "mapa", "planos-tutor", "minha-assinatura"]; // só rotas que o portal tem
  var ROTULOS = { agendamento: "Lembrete de agendamento", vouchers: "Vouchers do mês" };
  var INTERVALO_MS = 30000;

  var consentiu = false;
  var disponivel = false;
  var estado = { idConta: null, sessao: null, iniciado: false, boasVindas: false, pendentes: [], naoLidas: 0, buscando: false };

  /* ---------- utilidades ---------- */
  function criar(tag, classe, texto) {
    var e = document.createElement(tag);
    if (classe) e.className = classe;
    if (texto != null) e.textContent = texto;
    return e;
  }
  function novoId() {
    return window.crypto && crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random().toString(16).slice(2);
  }
  function lerSessao() {
    try { return sessionStorage.getItem("ppc_sessao"); } catch (e) { return null; }
  }
  function guardarSessao(id) {
    try { sessionStorage.setItem("ppc_sessao", id); } catch (e) { /* sem armazenamento: vale só nesta página */ }
  }
  // Converte **negrito** em <strong> depois de escapar o HTML (nada do servidor vira marcação)
  function formatar(texto) {
    var seguro = String(texto).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
    return seguro.replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>").replace(/\n/g, "<br>");
  }

  /* ---------- conta (vem do auth.js do portal) ---------- */
  function usuario() {
    var A = window.PetPassAuth;
    return A && A.estado ? A.estado.usuario : null;
  }
  function idConta() { var u = usuario(); return u ? u.id : null; }
  function ehTutor() { var u = usuario(); return !!u && u.papel === "TUTOR"; }
  function token() {
    var A = window.PetPassAuth;
    if (!A || typeof A.token !== "function") return Promise.resolve(null);
    return Promise.resolve(A.token()).catch(function () { return null; });
  }

  /* ---------- interface ---------- */
  var raiz = criar("div"); raiz.id = "ppc";

  var botao = criar("button", "ppc-botao", "🐾");
  botao.type = "button";
  botao.setAttribute("aria-label", "Abrir o chat do PetPass");
  botao.setAttribute("aria-expanded", "false");
  var badge = criar("span", "ppc-badge");
  badge.setAttribute("aria-hidden", "true");
  botao.appendChild(badge);

  var janela = criar("section", "ppc-janela");
  janela.setAttribute("role", "dialog");
  janela.setAttribute("aria-label", "Chat do PetPass");

  var topo = criar("div", "ppc-topo");
  var titulo = criar("div");
  titulo.appendChild(criar("strong", null, "Assistente PetPass"));
  titulo.appendChild(criar("small", null, "Planos, parceiros e suporte"));
  var fechar = criar("button", "ppc-fechar", "✕");
  fechar.type = "button";
  fechar.setAttribute("aria-label", "Fechar o chat");
  topo.appendChild(titulo); topo.appendChild(fechar);

  var lista = criar("div", "ppc-mensagens");
  lista.setAttribute("aria-live", "polite");

  var form = criar("form", "ppc-form");
  var input = criar("input", "ppc-input");
  input.type = "text"; input.maxLength = 1000; input.autocomplete = "off";
  input.placeholder = "Digite sua mensagem";
  input.setAttribute("aria-label", "Mensagem");
  var enviar = criar("button", "ppc-enviar", "Enviar");
  enviar.type = "submit";
  form.appendChild(input); form.appendChild(enviar);

  janela.appendChild(topo); janela.appendChild(lista); janela.appendChild(form);
  raiz.appendChild(botao); raiz.appendChild(janela);

  function aberta() { return janela.classList.contains("ppc-aberta"); }
  function rolar() { lista.scrollTop = lista.scrollHeight; }

  function adicionar(classe, texto, comoHtml) {
    var el = criar("div", "ppc-msg " + classe);
    if (comoHtml) el.innerHTML = formatar(texto); else el.textContent = texto;
    lista.appendChild(el);
    rolar();
    return el;
  }
  function etiqueta(texto, extra) {
    lista.appendChild(criar("div", "ppc-etiqueta" + (extra ? " " + extra : ""), texto));
  }
  function adicionarAcoes(acoes) {
    var validas = (acoes || []).filter(function (a) { return a && DESTINOS.indexOf(a.hash) !== -1 && a.rotulo; });
    if (!validas.length) return;
    var caixa = criar("div", "ppc-acoes");
    validas.forEach(function (a) {
      var b = criar("button", "ppc-acao", String(a.rotulo));
      b.type = "button";
      b.addEventListener("click", function () {
        location.hash = a.hash;
        if (window.innerWidth < 640) fecharJanela(); // no celular o chat cobriria a tela de destino
      });
      caixa.appendChild(b);
    });
    lista.appendChild(caixa);
    rolar();
  }

  function atualizarBadge(n) {
    var subiu = n > estado.naoLidas;
    estado.naoLidas = n;
    badge.textContent = n > 9 ? "9+" : String(n);
    badge.classList.toggle("ppc-visivel", n > 0);
    botao.setAttribute("aria-label", n > 0 ? "Abrir o chat do PetPass, " + n + " novas notificações" : "Abrir o chat do PetPass");
    if (subiu) {
      badge.classList.remove("ppc-pulo");
      void badge.offsetWidth; // reinicia a animação
      badge.classList.add("ppc-pulo");
    }
  }

  /* ---------- chamadas ao serviço ---------- */
  function chamar(rota, corpo) {
    return token().then(function (tk) {
      var cab = {"X-Chat-Consentimento":"1"};
      var opcoes = { method: corpo === undefined ? "GET" : "POST", headers: cab };
      if (corpo !== undefined) { cab["Content-Type"] = "application/json"; opcoes.body = JSON.stringify(corpo); }
      if (tk) cab.Authorization = "Bearer " + tk;
      return fetch(BASE + rota, opcoes);
    }).then(function (resp) {
      return resp.json().catch(function () { return {}; }).then(function (dados) {
        if (!resp.ok) {
          var e = new Error(dados.erro || "Erro inesperado.");
          e.status = resp.status;
          throw e;
        }
        return dados;
      });
    });
  }
  function textoDoErro(e) {
    if (e && e.status === 401) return "Sua sessão expirou. Entre de novo para continuar.";
    if (e && e.status) return e.message;
    return "Não consegui conectar ao atendimento. Tente novamente em instantes.";
  }

  /* ---------- notificações (só para tutor logado) ---------- */
  function entregar() {
    var lote = estado.pendentes;
    estado.pendentes = [];
    if (!lote.length) { atualizarBadge(0); return Promise.resolve(); }
    lote.forEach(function (n) {
      etiqueta(ROTULOS[n.tipo] || "Lembrete", "ppc-lembrete");
      adicionar("ppc-bot ppc-aviso", n.texto, true);
    });
    atualizarBadge(0);
    return chamar("/notificacoes/lidas", { session_id: estado.sessao, ids: lote.map(function (n) { return n.id; }) })
      .catch(function () { /* tenta de novo na próxima vez */ });
  }

  function buscarNotificacoes() {
    if (!consentiu || estado.buscando) return Promise.resolve();
    if (!ehTutor()) { estado.pendentes = []; atualizarBadge(0); return Promise.resolve(); }
    estado.buscando = true;
    var minha = estado.sessao;
    return chamar("/notificacoes").then(function (d) {
      if (minha !== estado.sessao) return null;
      estado.pendentes = d.notificacoes || [];
      if (aberta() && estado.boasVindas) return entregar(); // chat aberto: mostra na hora
      atualizarBadge(d.nao_lidas || 0);                      // chat fechado: só acende a bolinha
      return null;
    }).catch(function () { /* sem conexão: tenta no próximo ciclo */ })
      .then(function () { estado.buscando = false; });
  }

  /* ---------- conversa ---------- */
  function iniciar() {
    if (estado.iniciado) { buscarNotificacoes(); return; }
    estado.iniciado = true;
    var minha = estado.sessao;
    chamar("/start", { session_id: minha }).then(function (d) {
      if (minha !== estado.sessao) return;
      adicionar("ppc-bot", d.resposta, true);
      estado.boasVindas = true;
      buscarNotificacoes();
    }).catch(function (e) {
      if (minha !== estado.sessao) return;
      adicionar("ppc-erro", textoDoErro(e));
      estado.iniciado = false;
    });
  }

  function abrir() {
    janela.classList.add("ppc-aberta");
    botao.setAttribute("aria-expanded", "true");
    input.focus();
    if (!disponivel) { lista.textContent = "Assistente indisponível."; form.hidden = true; return; }
    if (consentiu) iniciar();
    else {
      form.hidden = true;
      lista.textContent = "A Groq recebe suas mensagens e o contexto da conta para responder. A IA pode errar. Lembretes são pessoais: confirme horários com a loja. Você pode apagar o histórico e a memória aqui.";
      const aceitar = criar("button", "btn", "Aceitar e conversar");
      aceitar.onclick = () => { consentiu = true; form.hidden = false; lista.textContent = ""; iniciar(); };
      lista.appendChild(aceitar);
    }
  }
  function fecharJanela() {
    janela.classList.remove("ppc-aberta");
    botao.setAttribute("aria-expanded", "false");
    botao.focus();
  }

  // Entrou, saiu ou trocou de conta: a conversa recomeça
  function conferirConta() {
    var atual = idConta();
    if (atual === estado.idConta) return;
    consentiu = false;
    estado.idConta = atual;
    estado.sessao = novoId();
    guardarSessao(estado.sessao);
    estado.iniciado = false; estado.boasVindas = false; estado.pendentes = [];
    atualizarBadge(0);
    lista.textContent = "";
    if (aberta()) abrir(); else buscarNotificacoes();
  }

  botao.addEventListener("click", function () { if (aberta()) fecharJanela(); else abrir(); });
  fechar.addEventListener("click", fecharJanela);
  janela.addEventListener("keydown", function (ev) { if (ev.key === "Escape") fecharJanela(); });

  form.addEventListener("submit", function (ev) {
    ev.preventDefault();
    var texto = input.value.trim();
    if (!texto || !consentiu || !disponivel) return;
    var minha = estado.sessao;

    adicionar("ppc-user", texto, false);
    input.value = "";
    enviar.disabled = true;
    var digitando = criar("div", "ppc-digitando", "Digitando…");
    lista.appendChild(digitando);
    rolar();

    chamar("/chat", { session_id: minha, message: texto }).then(function (d) {
      digitando.remove();
      if (minha !== estado.sessao) return;
      adicionar("ppc-bot", d.resposta, true);
      adicionarAcoes(d.acoes);
      buscarNotificacoes(); // o agendamento combinado pode ter gerado um aviso
    }).catch(function (e) {
      digitando.remove();
      if (minha === estado.sessao) adicionar("ppc-erro", textoDoErro(e));
    }).then(function () {
      enviar.disabled = false;
      input.focus();
    });
  });

  /* ---------- início ---------- */
  async function montar() {
    try {
      const cfg = await (await fetch(BASE + "/config")).json();
      if (!cfg.habilitado) return;
      disponivel = cfg.disponivel;
    } catch (_) { disponivel = false; }
    const apagar = criar("button", "ppc-acao", "Esquecer meus dados no assistente");
    apagar.onclick = async () => {
      if (!idConta() || !confirm("Apagar suas conversas, memória e lembretes?")) return;
      try { await chamar("/esquecer", {}); estado.sessao = novoId(); guardarSessao(estado.sessao);
        estado.iniciado = false; estado.pendentes = []; atualizarBadge(0); lista.textContent = "Dados apagados."; }
      catch (e) { adicionar("ppc-erro", textoDoErro(e)); }
    };
    janela.insertBefore(apagar, form);
    const mostrar = () => { apagar.hidden = !idConta(); };
    window.addEventListener("petpass:sessao", mostrar); mostrar();
    document.body.appendChild(raiz);
    estado.idConta = idConta();
    estado.sessao = lerSessao() || novoId();
    guardarSessao(estado.sessao);
    window.addEventListener("petpass:sessao", conferirConta); // disparado pelo auth.js ao entrar/sair
    setInterval(function () { if (!document.hidden) buscarNotificacoes(); }, INTERVALO_MS);
    document.addEventListener("visibilitychange", function () { if (!document.hidden) buscarNotificacoes(); });
    buscarNotificacoes();
  }
  if (document.body) montar(); else document.addEventListener("DOMContentLoaded", montar);
})();
