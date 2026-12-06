/*
 * Pet Pass: ligação do portal com a API.
 *  - request():    chamada à API; manda o token do login (Authorization: Bearer) quando há usuário logado
 *  - Planos:       lê GET /v1/planos (se a API estiver fora, mantém os dados de exemplo do desenho)
 *  - Perfil da loja: mostra e troca a logo e a capa da loja do lojista logado
 *
 * Para apontar para outro endereço, defina antes deste script:
 *   <script>window.PETPASS_API_URL = "https://api.seudominio.com";</script>
 */
(function () {
  var ORIGEM = (window.PETPASS_API_URL || "http://localhost:8080").replace(/\/$/, "");
  var API = ORIGEM + "/v1";
  var MAX_BYTES = 2 * 1024 * 1024;               // mesmo limite da API
  var TIPOS = ["image/png", "image/jpeg"];

  /* ---------- utilidades ---------- */
  function esc(v) {
    return String(v).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }
  function erroHttp(texto) {
    var e = new Error(texto);
    e.http = true;
    return e;
  }

  /* ---------- chamadas à API (com o token do login) ---------- */
  var provedorDeToken = null;
  function definirProvedorDeToken(fn) { provedorDeToken = fn; }

  function request(caminho, opcoes) {
    opcoes = opcoes || {};
    var cabecalhos = {};
    Object.keys(opcoes.headers || {}).forEach(function (k) { cabecalhos[k] = opcoes.headers[k]; });
    var pegar = provedorDeToken ? provedorDeToken() : Promise.resolve(null);
    return Promise.resolve(pegar).then(function (token) {
      if (token) cabecalhos.Authorization = "Bearer " + token;
      var final = {};
      Object.keys(opcoes).forEach(function (k) { final[k] = opcoes[k]; });
      final.headers = cabecalhos;
      return fetch(API + caminho, final);
    });
  }

  /* ---------- Planos ---------- */
  var TAGLINE = { SILVER: "Para o banho do dia a dia.", GOLD: "Com tosa geral.", PLATINUM: "Com tosa estilizada." };
  var CLASSE = { SILVER: "silver", GOLD: "gold", PLATINUM: "platinum" };

  function preco(n) { return "R$ " + Number(n).toFixed(2).replace(".", ","); }
  function frase(nome) { return nome.charAt(0).toUpperCase() + nome.slice(1).toLowerCase(); }

  function planoHtml(p, acao, mostrarPreco = true) {
    var itens = (p.servicos || []).map(function (s) { return "<li>" + esc(frase(s.nome)) + "</li>"; });
    itens.push("<li>" + esc(p.vouchersMes) + " vouchers por mês</li>");
    itens.push("<li>" + esc(p.descontoPct) + "% de desconto em rações das marcas parceiras</li>");
    return '<article class="plan ' + (CLASSE[p.codigo] || "") + '">' +
      "<header><h2>" + esc(p.nome) + "</h2><p>" + esc(TAGLINE[p.codigo] || "") + "</p></header>" +
      '<div class="body">' + (mostrarPreco ? '<p class="price">' + preco(p.precoMensal) + "<small>/mês</small></p>" : "") +
      "<ul>" + itens.join("") + "</ul>" + (acao || "") + "</div></article>";
  }

  var catalogoPlanos;
  function listarPlanos() {
    if (!catalogoPlanos) {
      catalogoPlanos = request("/planos")
        .then(function (r) { if (!r.ok) throw new Error("HTTP " + r.status); return r.json(); })
        .then(function (lista) {
          if (!Array.isArray(lista) || lista.length === 0) throw new Error("lista vazia");
          return lista;
        })
        .catch(function (erro) { catalogoPlanos = null; throw erro; });
    }
    return catalogoPlanos;
  }

  function carregarPlanos() {
    var caixa = document.querySelector("#planos .plans");
    if (!caixa || typeof fetch !== "function") return;
    listarPlanos()
      .then(function (lista) {
        caixa.innerHTML = lista.map(function (plano) { return planoHtml(plano); }).join("");
        caixa.setAttribute("data-fonte", "api");
      })
      .catch(function (erro) {
        caixa.setAttribute("data-fonte", "exemplo");
        if (window.console) console.warn("Pet Pass: usando planos de exemplo (" + erro.message + ")");
      });
  }

  /* ---------- Perfil da loja (logo e capa) ---------- */
  var perfil = null;                                // preenchido por iniciarPerfil()

  function iniciarPerfil() {
    var raiz = document.querySelector("[data-perfil]");
    if (!raiz || typeof fetch !== "function") return;

    var statusEl = raiz.querySelector("[data-pf-status]");
    var loja = null;
    var cards = {};

    ["logo", "capa"].forEach(function (tipo) {
      var c = raiz.querySelector('[data-pf="' + tipo + '"]');
      cards[tipo] = {
        el: c,
        preview: c.querySelector("[data-pf-preview]"),
        arquivo: c.querySelector("[data-pf-file]"),
        escolher: c.querySelector("[data-pf-pick]"),
        enviar: c.querySelector("[data-pf-send]"),
        msg: c.querySelector("[data-pf-msg]"),
        selecionado: null,
        urlLocal: null
      };
    });

    function status(texto) { if (statusEl) statusEl.textContent = texto || ""; }
    function mensagem(tipo, texto, classe) {
      var m = cards[tipo].msg;
      m.textContent = texto || "";
      m.className = "pf-msg" + (classe ? " " + classe : "");
    }
    function mostrar(tipo, src) {
      var p = cards[tipo].preview;
      p.textContent = "";
      if (src) {
        var img = document.createElement("img");
        img.alt = tipo === "logo" ? "Logo da loja" : "Capa da loja";
        img.src = src;
        p.appendChild(img);
      } else {
        var sp = document.createElement("span");
        sp.textContent = "Sem imagem";
        p.appendChild(sp);
      }
    }
    function absoluta(caminho) { return caminho ? ORIGEM + caminho : null; }
    function limparLocal(tipo) {
      var c = cards[tipo];
      if (c.urlLocal && window.URL && URL.revokeObjectURL) URL.revokeObjectURL(c.urlLocal);
      c.urlLocal = null; c.selecionado = null; c.enviar.disabled = true; c.arquivo.value = "";
    }
    function habilitar(sim) {
      ["logo", "capa"].forEach(function (t) { cards[t].escolher.disabled = !sim; });
    }
    function semLoja(texto) {
      loja = null;
      habilitar(false);
      ["logo", "capa"].forEach(function (t) { limparLocal(t); mensagem(t, ""); mostrar(t, null); });
      status(texto);
    }
    function mostrarLoja(l) {
      loja = l;
      habilitar(true);
      ["logo", "capa"].forEach(function (t) { limparLocal(t); mensagem(t, ""); mostrar(t, absoluta(l[t + "Url"])); });
      var rotulo = l.credenciamento === "RECUSADA" ? " · cadastro recusado"
        : l.ativo ? " · loja aprovada" : " · cadastro em análise";
      status(l.nome + rotulo);
    }

    function carregarLoja() {
      status("Carregando…");
      request("/estabelecimento")
        .then(function (r) {
          if (r.status === 401) throw erroHttp("Sua sessão expirou. Entre de novo.");
          if (r.status === 403) throw erroHttp("Esta conta não é de lojista.");
          if (r.status === 404) { semLoja("Você ainda não cadastrou uma loja."); return null; }
          if (!r.ok) throw erroHttp("Não consegui carregar a loja. Tente de novo.");
          return r.json();
        })
        .then(function (l) { if (l) mostrarLoja(l); })
        .catch(function (erro) {
          semLoja(erro && erro.http ? erro.message : "Não consegui falar com a API. Ela está no ar?");
        });
    }

    function escolher(tipo) {
      var c = cards[tipo];
      var f = c.arquivo.files && c.arquivo.files[0];
      limparLocal(tipo);
      if (!f) { mensagem(tipo, ""); return; }
      if (TIPOS.indexOf(f.type) === -1) { mensagem(tipo, "Formato não aceito. Use PNG ou JPEG.", "erro"); return; }
      if (f.size > MAX_BYTES) { mensagem(tipo, "O arquivo passa de 2 MB. Escolha uma imagem menor.", "erro"); return; }
      c.selecionado = f;
      c.urlLocal = (window.URL && URL.createObjectURL) ? URL.createObjectURL(f) : null;
      if (c.urlLocal) mostrar(tipo, c.urlLocal);
      c.enviar.disabled = false;
      mensagem(tipo, "Pré-visualização. Clique em salvar para enviar.");
    }

    function enviar(tipo) {
      var c = cards[tipo];
      if (!c.selecionado || !loja) return;
      var dados = new FormData();
      dados.append("arquivo", c.selecionado);
      c.enviar.disabled = true; c.escolher.disabled = true;
      mensagem(tipo, "Enviando…");
      request("/estabelecimento/" + tipo, { method: "PUT", body: dados })
        .then(function (r) {
          if (r.status === 401) throw erroHttp("Sua sessão expirou. Entre de novo.");
          if (r.status === 403) throw erroHttp("Esta conta não pode alterar a loja.");
          if (r.status === 413) throw erroHttp("O arquivo passa de 2 MB.");
          if (r.status === 415) throw erroHttp("Formato não aceito. Use PNG ou JPEG.");
          if (r.status === 404) throw erroHttp("Loja não encontrada.");
          if (!r.ok) throw erroHttp("Não foi possível salvar. Tente de novo.");
          return r.json();
        })
        .then(function (nova) {
          loja = nova;
          limparLocal(tipo);
          mostrar(tipo, absoluta(nova[tipo + "Url"]));
          mensagem(tipo, tipo === "logo" ? "Logo atualizada." : "Capa atualizada.", "ok");
        })
        .catch(function (erro) {
          // erros marcados com .http vieram da API; qualquer outro é falha de rede (fetch rejeitou)
          mensagem(tipo, erro && erro.http ? erro.message : "Não consegui falar com a API. Ela está no ar?", "erro");
          c.enviar.disabled = !c.selecionado;
        })
        .then(function () { c.escolher.disabled = !loja; });
    }

    ["logo", "capa"].forEach(function (tipo) {
      var c = cards[tipo];
      c.escolher.addEventListener("click", function () { c.arquivo.click(); });
      c.arquivo.addEventListener("change", function () { escolher(tipo); });
      c.enviar.addEventListener("click", function () { enviar(tipo); });
    });
    window.addEventListener("hashchange", function () {
      if (location.hash === "#perfil") carregarLoja();
    });
    habilitar(false);
    perfil = { carregarLoja: carregarLoja, semLoja: semLoja };
  }

  window.PetPassApi = {
    base: API,
    origem: ORIGEM,
    request: request,
    definirProvedorDeToken: definirProvedorDeToken,
    carregarPlanos: carregarPlanos,
    listarPlanos: listarPlanos,
    planoHtml: planoHtml,
    carregarLoja: function () { if (perfil) perfil.carregarLoja(); },
    limparPerfil: function (texto) { if (perfil) perfil.semLoja(texto || "Entre na sua conta para personalizar a loja."); }
  };
  carregarPlanos();
  iniciarPerfil();
})();
