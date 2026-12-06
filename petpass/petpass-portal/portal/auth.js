/*
 * Pet Pass: login e cadastro de tutor e lojista (Firebase Auth + API).
 *
 * Como funciona:
 *  - O login/cadastro de e-mail e senha acontece no Firebase (a senha nunca passa pela nossa API).
 *  - Depois do login, o portal chama a API com o token do Firebase:
 *      GET  /v1/me             -> o cadastro do usuário (papel e status)
 *      POST /v1/me             -> primeiro acesso (tutor ou lojista)
 *      POST /v1/estabelecimento-> cadastro da loja (CNPJ, nome, tipo)
 *  - Quem decide o papel e o status é a API; o portal só pede.
 *  - Telas internas só abrem com o usuário logado (a API também confere o token em cada chamada).
 *
 * Enquanto firebase-config.js não for preenchido, o portal continua navegável com os dados de exemplo.
 */
(function () {
  var Api = window.PetPassApi;
  if (!Api) return;
  var cfg = window.PETPASS_FIREBASE || {};

  var PUBLICAS = ["login", "cadastro", "termos", "politica-de-privacidade", "mapa", "loja-publica", "estado"];
  var ROTAS_TUTOR = ["minha-assinatura", "planos-tutor", "resgatar", "historico", "perfil-tutor", "pets"];
  function tutor() { return estado.usuario && estado.usuario.papel === "TUTOR"; }
  function inicio() {
    if (!estado.usuario) return "mapa";
    if (estado.usuario.papel === "ADMIN") return "admin";
    return tutor() ? "minha-assinatura" : "inicio";
  }
  var CATEGORIAS = { "pet shop": "PET_SHOP", "clínica veterinária": "CLINICA", "banho e tosa": "BANHO_E_TOSA", "hotel pet": "HOTEL_PET" };
  var CODIGOS = {
    "auth/invalid-credential": "E-mail ou senha incorretos.",
    "auth/invalid-login-credentials": "E-mail ou senha incorretos.",
    "auth/wrong-password": "E-mail ou senha incorretos.",
    "auth/user-not-found": "E-mail ou senha incorretos.",
    "auth/invalid-email": "E-mail inválido.",
    "auth/email-already-in-use": 'Este e-mail já tem cadastro. Use "Entrar".',
    "auth/weak-password": "A senha é fraca. Use pelo menos 8 caracteres.",
    "auth/too-many-requests": "Muitas tentativas. Aguarde um pouco e tente de novo.",
    "auth/network-request-failed": "Sem conexão com o Firebase. Verifique a internet.",
    "auth/user-disabled": "Esta conta está desativada.",
    "auth/operation-not-allowed": "O login por e-mail e senha não está ativado no Firebase."
  };

  var estado = { fb: null, auth: null, usuario: null, loja: null, pronto: false, ocupado: false, completar: false, erroSdk: false };

  /* ---------- utilidades ---------- */
  function $(id) { return document.getElementById(id); }
  function valor(id) { var e = $(id); return e ? e.value.trim() : ""; }
  function rota() { return (location.hash || "").replace("#", ""); }
  function irPara(nome) { if (location.hash !== "#" + nome) location.hash = nome; }
  function configurado() {
    return ["apiKey", "authDomain", "projectId", "appId"].every(function (k) {
      return typeof cfg[k] === "string" && cfg[k] && cfg[k].indexOf("COLE_AQUI") === -1;
    });
  }
  function cnpjValido(v) {
    var d = String(v || "").replace(/\D/g, "");
    if (d.length !== 14 || /^(\d)\1+$/.test(d)) return false;
    function dv(n) {
      var peso = n - 7, soma = 0;
      for (var i = 0; i < n; i++) { soma += Number(d.charAt(i)) * peso--; if (peso < 2) peso = 9; }
      var r = soma % 11;
      return r < 2 ? 0 : 11 - r;
    }
    return Number(d.charAt(12)) === dv(12) && Number(d.charAt(13)) === dv(13);
  }

  /* ---------- mensagens e botão ocupado ---------- */
  function aviso(form, texto, tipo) {
    if (!form) return;
    var p = form.querySelector("[data-auth-msg]");
    if (!p) {
      p = document.createElement("p");
      p.setAttribute("data-auth-msg", "");
      p.setAttribute("role", "status");
      var botao = form.querySelector('button[type="submit"]');
      if (botao && botao.parentNode) botao.parentNode.insertBefore(p, botao); else form.appendChild(p);
    }
    p.textContent = texto || "";
    p.className = "auth-msg" + (tipo === "ok" ? " ok" : "");
    p.hidden = !texto;
  }
  function carregando(form, sim) {
    var b = form.querySelector('button[type="submit"]');
    if (b) { b.disabled = !!sim; b.setAttribute("aria-busy", sim ? "true" : "false"); }
  }
  function traduzir(err) {
    if (err && err.http) return err.message;
    if (err && err.code && CODIGOS[err.code]) return CODIGOS[err.code];
    if (err && err.name === "TypeError") return "Não consegui falar com a API. Ela está no ar?";
    return "Não foi possível concluir. Tente de novo.";
  }
  function pronto(form) {
    if (location.protocol === "file:") {
      aviso(form, "Abra o portal por um servidor local (http://localhost:3000), não direto do arquivo.");
      return false;
    }
    if (!configurado()) {
      aviso(form, "O login ainda não foi configurado: preencha o arquivo firebase-config.js.");
      return false;
    }
    if (estado.erroSdk) {
      aviso(form, "Não consegui carregar o Firebase. Verifique a internet.");
      return false;
    }
    if (!estado.auth) {
      aviso(form, "Carregando o Firebase… tente de novo em instantes.");
      return false;
    }
    return true;
  }

  /* ---------- API ---------- */
  function lerJson(r) {
    return r.text().then(function (t) { try { return t ? JSON.parse(t) : null; } catch (e) { return null; } });
  }
  function chamar(caminho, opcoes) {
    return Api.request(caminho, opcoes).then(function (r) {
      return lerJson(r).then(function (corpo) { return { status: r.status, ok: r.ok, corpo: corpo }; });
    });
  }
  function enviarJson(caminho, dados) {
    return chamar(caminho, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(dados) });
  }
  function erroDaApi(r) {
    var msg;
    if (r.status === 409) msg = (r.corpo && r.corpo.detail) || "Esses dados já estão cadastrados.";
    else if (r.status === 400) msg = "Confira os dados informados.";
    else if (r.status === 401) msg = "Sessão inválida. Entre de novo.";
    else if (r.status === 403) msg = (r.corpo && r.corpo.detail) || "Acesso não permitido.";
    else msg = "A API teve um problema. Tente de novo em instantes.";
    var e = new Error(msg);
    e.http = true;
    e.status = r.status;
    return e;
  }

  /* ---------- sessão ---------- */
  function token() {
    return (estado.auth && estado.auth.currentUser) ? estado.auth.currentUser.getIdToken() : Promise.resolve(null);
  }
  function atualizarCabecalho() {
    var who = document.querySelector(".who");
    var nome = estado.loja ? estado.loja.nome : (estado.usuario ? estado.usuario.nome : null);
    if (who && who.firstChild && who.firstChild.nodeType === 3) who.firstChild.nodeValue = nome ? nome + " · " : "";
    document.body.dataset.papel = estado.usuario ? estado.usuario.papel : "";
    var marca = document.querySelector(".bar .brand");
    marca.href = "#" + inicio();
    marca.dataset.go = inicio();
    window.dispatchEvent(new Event("petpass:sessao"));
  }
  function atualizarAviso() {
    var inicio = $("inicio");
    if (!inicio) return;
    var p = inicio.querySelector("[data-pendente]");

    if (!p) {
      p = document.createElement("p");
      p.className = "aviso";
      p.setAttribute("data-pendente", "");
      inicio.insertBefore(p, inicio.firstChild);
    }
    var mensagens = { APROVADA: "Loja aprovada.", PENDENTE: "Seu cadastro está em análise.",
      RECUSADA: "Cadastro recusado. " + (estado.loja?.motivo || "") };
    p.textContent = mensagens[estado.loja?.credenciamento] || "Falta cadastrar a sua loja.";
    if (estado.loja && (estado.loja.dados?.latitude == null || estado.loja.dados?.longitude == null)) {
      p.textContent += " Sem coordenadas, a loja não aparece no mapa.";
    }
    p.hidden = estado.usuario?.papel !== "LOJISTA";
  }
  function limpar() {
    estado.usuario = null; estado.loja = null; estado.completar = false;
    $("c-papel").disabled = false;
    $("c-email").readOnly = false;
    atualizarAviso();
    Api.limparPerfil();
    atualizarCabecalho();
  }
  function sair() {
    var p = (estado.fb && estado.auth) ? estado.fb.signOut(estado.auth) : Promise.resolve();
    limpar();
    return Promise.resolve(p).catch(function () {});
  }
  // Descobre quem é o usuário no Pet Pass: ok | sem-cadastro | erro
  function sincronizar() {
    return chamar("/me").then(async function (r) {
      if (r.status === 404) return { status: "sem-cadastro" };
      if (!r.ok) return { status: "erro", resposta: r };
      if (r.corpo.termosAceitos !== r.corpo.termosVigentes) {
        if (!confirm("Você aceita os Termos de Uso na versão " +
            r.corpo.termosVigentes + " e declara que leu a Política de Privacidade? Para ler antes, escolha Cancelar.")) {
          await sair(); irPara("termos"); return {status:"termos"};
        }
        const aceite = await enviarJson("/me/termos", {versao:r.corpo.termosVigentes});
        if (!aceite.ok) return {status:"erro",resposta:aceite};
        r.corpo.termosAceitos = r.corpo.termosVigentes;
      }
      estado.usuario = r.corpo;
      if (r.corpo.papel !== "LOJISTA") {
        estado.loja = null;
        atualizarCabecalho();
        return { status: "ok" };
      }
      return chamar("/estabelecimento").then(function (l) {
        if (!l.ok && l.status !== 404) { estado.usuario = null; return { status: "erro", resposta: l }; }
        estado.loja = l.ok ? l.corpo : null;
        atualizarCabecalho();
        atualizarAviso();
        return { status: estado.loja ? "ok" : "sem-loja" };
      });
    });
  }
  function guardar() {
    if (!estado.pronto) return;
    var nome = rota(), papel = estado.usuario?.papel;
    var lojista = ["inicio", "planos", "checkin", "parceiros", "relatorios", "perfil", "atendimentos", "solicitacoes-adesao"];
    if (!nome) return;
    if (!PUBLICAS.includes(nome) && !ROTAS_TUTOR.includes(nome) && !lojista.includes(nome) && nome !== "admin") {
      return window.PetPassRede?.estado("Página não encontrada", "Confira o endereço ou volte ao mapa.");
    }
    if (PUBLICAS.includes(nome)) return;
    if ((ROTAS_TUTOR.includes(nome) && papel === "TUTOR") ||
        (lojista.includes(nome) && papel === "LOJISTA") || (nome === "admin" && papel === "ADMIN")) return;
    window.PetPassRede?.estado("Sem permissão", papel ? "Esta área pertence a outro perfil." : "Entre com uma conta autorizada.");
  }
  function aoMudarUsuario(user) {
    estado.pronto = true;
    if (estado.ocupado) return;                         // login/cadastro em andamento cuidam da navegação
    if (!user) { limpar(); guardar(); return; }
    sincronizar().then(function (r) {
      if (r.status === "sem-cadastro" || r.status === "sem-loja") prepararCadastro(user.email, r.status);
    }).catch(function () {}).then(function () {
      guardar();
      if (estado.usuario?.papel === "LOJISTA") Api.carregarLoja();
    });
  }

  /* ---------- fluxos ---------- */
  function termosOk(form) {
    var terms = form.querySelector("[data-terms]"), err = form.querySelector("[data-err]");
    if (terms && !terms.checked) {
      if (err) err.hidden = false;
      terms.setAttribute("aria-invalid", "true");
      terms.focus();
      return false;
    }
    return true;
  }

  function entrar(form) {
    var email = valor("l-email"), senha = $("l-senha").value;
    if (!termosOk(form)) return;
    if (!email || !senha) { aviso(form, "Informe o e-mail e a senha."); return; }
    if (!pronto(form)) return;
    aviso(form, ""); carregando(form, true); estado.ocupado = true;
    estado.fb.signInWithEmailAndPassword(estado.auth, email, senha)
      .then(sincronizar)
      .then(function (r) {
        if (r.status === "termos") return;
        if (r.status === "ok") {
          estado.ocupado = false;
          irPara(inicio());
          if (estado.usuario?.papel === "LOJISTA") Api.carregarLoja();
          return;
        }
        if (r.status === "sem-cadastro" || r.status === "sem-loja") {
          prepararCadastro(email, r.status);
          return;
        }
        throw erroDaApi(r.resposta);
      })
      .catch(function (err) { aviso(form, traduzir(err)); })
      .then(function () { estado.ocupado = false; carregando(form, false); });
  }

  function atualizarCamposCadastro() {
    var loja = valor("c-papel") === "LOJISTA";
    var nome = $("c-nome");
    var rotulo = loja ? "Nome do estabelecimento" : "Seu nome";
    nome.labels[0].textContent = rotulo;
    nome.placeholder = rotulo;
    nome.autocomplete = loja ? "organization" : "name";
    document.querySelectorAll("[data-campo-loja], #cadastro-dados-loja").forEach(function (el) { el.hidden = !loja; });
  }

  function prepararCadastro(email, status) {
    var papel = $("c-papel");
    var semLoja = status === "sem-loja";
    estado.completar = true;
    papel.disabled = semLoja;
    if (semLoja) papel.value = "LOJISTA";
    $("c-email").value = email || "";
    $("c-email").readOnly = true;
    atualizarCamposCadastro();
    irPara("cadastro");
    aviso(document.querySelector('form[data-form="signup"]'), semLoja
      ? "Falta cadastrar sua loja. Preencha os dados abaixo."
      : "Sua conta existe. Escolha o perfil para concluir o cadastro.", "ok");
  }

  async function cadastrar(form) {
    var nome = valor("c-nome"), email = valor("c-email"), senha = $("c-senha").value;
    var papel = valor("c-papel"), loja = papel === "LOJISTA";
    var cnpj = valor("c-cnpj"), categoria = CATEGORIAS[valor("c-tipo").toLowerCase()];
    if (!termosOk(form)) return;
    if (nome.length < 2) { aviso(form, loja ? "Informe o nome do estabelecimento." : "Informe seu nome."); return; }
    if (loja && !cnpjValido(cnpj)) { aviso(form, "CNPJ inválido. Confira os números."); return; }
    if (!estado.completar) {
      if (!email || email.indexOf("@") < 1) { aviso(form, "Informe um e-mail válido."); return; }
      if (senha.length < 8) { aviso(form, "Use uma senha com pelo menos 8 caracteres."); return; }
    }
    if (!pronto(form)) return;
    aviso(form, ""); carregando(form, true); estado.ocupado = true;

    try {
      if (!estado.completar) {
        await estado.fb.createUserWithEmailAndPassword(estado.auth, email, senha);
        estado.completar = true;
        $("c-email").readOnly = true;
      }
      var cadastro = await enviarJson("/me", { papel: papel, nome: nome, aceiteLgpd: true, termosVersao: "2026-12-01" });
      if (!cadastro.ok) throw erroDaApi(cadastro);
      if (loja && cadastro.corpo.papel === "LOJISTA") {
        $("c-papel").disabled = true;
        var atual = await chamar("/estabelecimento");
        if (atual.status === 404) {
          atual = await enviarJson("/estabelecimento", { nome: nome, cnpj: cnpj.replace(/\D/g, ""), categoria: categoria, dados: window.PetPassRede?.lerDados(document.getElementById("cadastro-dados-loja")) });
        }
        if (!atual.ok) throw erroDaApi(atual);
      }
      var r = await sincronizar();
      if (r.status === "sem-loja") { prepararCadastro(email, r.status); return; }
      if (r.status !== "ok") throw erroDaApi(r.resposta);
      estado.completar = false;
      $("c-papel").disabled = false;
      $("c-email").readOnly = false;
      irPara(inicio());
      if (estado.usuario?.papel === "LOJISTA") Api.carregarLoja();
    } catch (err) {
      aviso(form, traduzir(err));
    } finally {
      estado.ocupado = false;
      carregando(form, false);
    }
  }

  $("c-papel").addEventListener("change", atualizarCamposCadastro);

  function recuperarSenha(form) {
    var email = valor("l-email");
    if (!email) { aviso(form, 'Digite seu e-mail acima e clique em "Esqueci a senha" de novo.'); return; }
    if (!pronto(form)) return;
    estado.fb.sendPasswordResetEmail(estado.auth, email)
      .then(function () { return null; }, function (err) { return err; })
      .then(function (err) {
        if (err && err.code === "auth/invalid-email") { aviso(form, "E-mail inválido."); return; }
        // Mesma resposta exista ou não o e-mail, para não revelar quem tem conta.
        aviso(form, "Se esse e-mail tiver cadastro, enviamos o link para criar uma nova senha.", "ok");
      });
  }

  /* ---------- ligação com a página (antes dos handlers do desenho, em fase de captura) ---------- */
  document.addEventListener("submit", function (e) {
    var f = e.target;
    if (!f || !f.matches || !f.matches("form[data-form]")) return;
    e.preventDefault();
    e.stopImmediatePropagation();                       // o handler de demonstração do desenho não roda
    if (f.getAttribute("data-form") === "login") entrar(f); else cadastrar(f);
  }, true);

  document.addEventListener("click", function (e) {
    var alvo = e.target && e.target.closest ? e.target : null;
    if (!alvo) return;
    var esqueci = alvo.closest("[data-forgot]");
    if (esqueci) { e.preventDefault(); e.stopImmediatePropagation(); recuperarSenha(esqueci.closest("form")); return; }
    if (alvo.closest("#logout")) sair();                // a navegação para #login segue normalmente
  }, true);

  window.addEventListener("hashchange", guardar);

  /* ---------- início ---------- */
  function carregarSdk() {
    return new Promise(function (resolve, reject) {
      if (window.PetPassFirebase) { resolve(window.PetPassFirebase); return; }
      var t = setTimeout(function () { reject(new Error("sdk")); }, 10000);
      window.addEventListener("petpass:firebase", function () { clearTimeout(t); resolve(window.PetPassFirebase); }, { once: true });
    });
  }

  Api.definirProvedorDeToken(token);
  if (configurado()) {
    carregarSdk().then(function (fb) {
      estado.fb = fb;
      var app = fb.initializeApp(cfg);
      estado.auth = fb.getAuth(app);
      estado.auth.languageCode = "pt";
      fb.onAuthStateChanged(estado.auth, aoMudarUsuario);
    }).catch(function () { estado.erroSdk = true; });
  }

  window.PetPassAuth = { estado: estado, sair: sair, sincronizar: sincronizar, guardar: guardar, token: token };
})();
