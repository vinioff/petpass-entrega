(function () {
  "use strict";

  const api = window.PetPassApi;
  const el = (id) => document.getElementById(id);
  const dataHora = new Intl.DateTimeFormat("pt-BR", {
    dateStyle: "short", timeStyle: "short", timeZone: "America/Sao_Paulo"
  });
  const moeda = new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" });
  const nomes = { SILVER: "Pet Silver", GOLD: "Pet Gold", PLATINUM: "Pet Platinum" };
  const servicos = {
    BANHO: "Banho", TOSA_HIGIENICA: "Tosa higiênica",
    TOSA_GERAL: "Tosa geral", TOSA_ESTILIZADA: "Tosa estilizada"
  };
  let pagina = 0;
  let leitura;
  let idSessao;

  function tutorId() {
    const usuario = window.PetPassAuth.estado.usuario;
    return usuario?.papel === "TUTOR" ? usuario.id : null;
  }

  function mensagem(tela, texto) {
    el(tela).querySelector("[data-tutor-msg]").textContent = texto;
  }

  async function json(caminho, opcoes) {
    const resposta = await api.request(caminho, opcoes);
    if (resposta.status === 401 && window.PetPassRede) {
      PetPassAuth.sair();
      PetPassRede.estado("Sessão expirada", "Entre novamente para continuar.");
    }
    const corpo = await resposta.json().catch(() => null);
    if (resposta.ok && corpo) return corpo;
    const erro = new Error(corpo?.detail || (
      resposta.status === 401 ? "Sua sessão expirou. Entre de novo." : "Tente de novo em instantes."
    ));
    erro.codigo = corpo?.code;
    throw erro;
  }

  function post(caminho, dados, signal) {
    const opcoes = { method: "POST", signal };
    if (dados) {
      opcoes.headers = { "Content-Type": "application/json" };
      opcoes.body = JSON.stringify(dados);
    }
    return json(caminho, opcoes);
  }

  function erroTexto(erro) {
    if (erro.name === "TimeoutError") return "O Pet Pass demorou para responder. Tente de novo.";
    return erro instanceof TypeError ? "Sem conexão com o Pet Pass. Tente de novo." : erro.message;
  }

  function texto(tag, valor) {
    const item = document.createElement(tag);
    item.textContent = valor;
    return item;
  }

  async function assinaturaAtual(signal) {
    try { return await json("/tutor/assinatura", { signal }); }
    catch (erro) {
      if (erro.codigo !== "SUBSCRIPTION_REQUIRED") throw erro;
      return null;
    }
  }

  async function assinatura(signal) {
    const dados = el("assinatura-dados");
    dados.hidden = el("cancelar-assinatura").hidden = el("ver-planos").hidden = el("assinatura-atualizar").hidden = true;
    const plano = await assinaturaAtual(signal);
    if (signal.aborted) return;
    if (!plano) {
      el("ver-planos").hidden = false;
      mensagem("minha-assinatura", "Você ainda não tem uma assinatura.");
      return;
    }

    const catalogoPromessa = api.listarPlanos().catch(() => []);
    const [cotas, catalogo] = await Promise.all([json("/tutor/cotas", { signal }), catalogoPromessa]);
    if (signal.aborted) return;
    const planoCatalogo = catalogo.find(item => item.codigo === plano.planoCodigo);
    const nomesDosServicos = new Map(planoCatalogo?.servicos.map(s => [s.codigo, s.nome]));
    const saldo = cotas.restantes + " de " + cotas.total + " vouchers disponíveis no mês";
    const incluidos = cotas.servicosIncluidos.map(codigo => nomesDosServicos.get(codigo) || servicos[codigo] || codigo).join(", ");
    dados.replaceChildren(texto("h2", planoCatalogo?.nome || nomes[plano.planoCodigo] || plano.planoCodigo));
    dados.hidden = false;
    if (plano.unidade) {
      const ativa = plano.status === "ATIVA";
      dados.append(texto("p", "Unidade: " + plano.unidade.nome));
      dados.append(texto("p", ativa ? saldo : "Os vouchers ficam disponíveis depois que a loja ativar o plano."));
      dados.append(texto("p", incluidos));
      mensagem("minha-assinatura", ativa ? "Plano ativo" : "Adesão solicitada. Aguardando ativação pela loja.");
      el("assinatura-atualizar").hidden = ativa;
      return;
    }

    if (plano.precoMensal != null) dados.append(texto("p", moeda.format(plano.precoMensal) + " por mês"));
    dados.append(texto("p", saldo), texto("p", incluidos));
    el("cancelar-assinatura").hidden = false;
    const estados = { ATIVA: "Plano ativo", AGUARDANDO_PAGAMENTO: "Aguardando pagamento",
      INADIMPLENTE: "Inadimplente. Regularize as cobranças vencidas para voltar a resgatar." };
    mensagem("minha-assinatura", estados[plano.status] || plano.status);
    const cobrancas = await json("/tutor/pagamentos", { signal });
    if (signal.aborted) return;
    for (const c of cobrancas.filter(c => c.status !== "PAGA")) {
      const info = texto("p", "Pix fictício • " + moeda.format(c.valor) + " • vencimento " + c.vencimento + " • " + c.pix);
      const qr = document.createElement("div");
      qr.className = "qr";
      if (window.PPqrSvg) qr.innerHTML = PPqrSvg(c.pix);
      dados.append(info, qr);
      if (c.permiteSimular) {
        const pagar = texto("button", "Simular pagamento");
        pagar.type = "button";
        pagar.className = "btn";
        pagar.onclick = async () => {
          pagar.disabled = true;
          try { await post("/tutor/pagamentos/" + c.id + "/simular"); await assinatura(signal); }
          catch (e) { if (!signal.aborted) mensagem("minha-assinatura", erroTexto(e)); pagar.disabled = false; }
        };
        dados.append(pagar);
      }
    }
  }

  const dialogoAdesao = el("adesao-dialogo");
  const enviarAdesao = el("adesao-enviar");
  let escolhaAdesao;

  function abrirAdesao(plano) {
    if (dialogoAdesao.open) return;
    escolhaAdesao = { plano, tutor: tutorId(), leitura: new AbortController(), pagina: 0 };
    el("adesao-plano").textContent = plano.nome;
    el("adesao-titulo").textContent = "Escolha uma loja credenciada";
    el("adesao-escolha").hidden = false;
    el("adesao-confirmacao").hidden = el("adesao-acompanhar").hidden = true;
    enviarAdesao.disabled = el("adesao-outra-loja").disabled = el("adesao-fechar").disabled = false;
    dialogoAdesao.showModal();
    el("adesao-titulo").focus();
    listarLojasAdesao(0);
  }

  function escolherLoja(loja) {
    escolhaAdesao.loja = loja;
    el("adesao-confirmar-plano").textContent = escolhaAdesao.plano.nome;
    el("adesao-confirmar-loja").textContent = loja.nome;
    el("adesao-escolha").hidden = true;
    el("adesao-confirmacao").hidden = false;
    el("adesao-msg").textContent = "";
    el("adesao-titulo").textContent = "Confirme a adesão";
    el("adesao-titulo").focus();
  }

  function cartaoLoja(loja) {
    const item = texto("li", "");
    item.className = "adesao-item";
    item.append(texto("h3", loja.nome));
    const endereco = [loja.endereco, loja.bairro, [loja.cidade, loja.uf].filter(Boolean).join(" · "), loja.cep]
      .filter(Boolean).join(", ");
    if (endereco) item.append(texto("p", endereco));
    if (loja.telefone) {
      const numero = loja.telefone.replace(/[^0-9+]/g, "");
      const contato = texto(/\d/.test(numero) ? "a" : "p", loja.telefone);
      if (contato.tagName === "A") contato.href = "tel:" + numero;
      item.append(contato);
    }
    const botao = texto("button", "Escolher loja");
    botao.className = "btn";
    botao.type = "button";
    botao.setAttribute("aria-label", "Escolher loja " + loja.nome);
    botao.onclick = () => escolherLoja(loja);
    item.append(botao);
    return item;
  }

  async function listarLojasAdesao(pagina) {
    const escolha = escolhaAdesao;
    if (!escolha || escolha.carregando) return;
    const signal = escolha.leitura.signal;
    escolha.carregando = true;
    escolha.pagina = pagina;
    const msg = el("adesao-msg");
    const lista = el("adesao-lojas");
    const paginacao = el("adesao-lojas-paginacao");
    const tentar = el("adesao-tentar");
    const reporFoco = tentar.contains(document.activeElement) || paginacao.contains(document.activeElement);
    lista.replaceChildren();
    paginacao.hidden = tentar.hidden = true;
    msg.textContent = "Carregando lojas…";
    try {
      const lojas = await json("/tutor/adesoes/lojas?size=8&page=" + pagina, { signal });
      if (signal.aborted) return;
      lista.replaceChildren(...lojas.itens.map(cartaoLoja));
      paginacao.hidden = lojas.totalPaginas < 2;
      el("adesao-lojas-anterior").disabled = pagina === 0;
      el("adesao-lojas-proxima").disabled = pagina + 1 >= lojas.totalPaginas;
      msg.textContent = lojas.itens.length ? "" : "Nenhuma loja credenciada disponível. Tente novamente mais tarde.";
    } catch (erro) {
      if (signal.aborted) return;
      msg.textContent = erroTexto(erro);
      tentar.hidden = false;
    } finally {
      escolha.carregando = false;
      if (!signal.aborted && reporFoco && document.activeElement === document.body) el("adesao-titulo").focus();
    }
  }

  function fecharAdesao() {
    escolhaAdesao?.leitura.abort();
    escolhaAdesao = null;
    if (dialogoAdesao.open) dialogoAdesao.close();
  }

  el("adesao-fechar").onclick = fecharAdesao;
  el("adesao-lojas-anterior").onclick = () => listarLojasAdesao(escolhaAdesao.pagina - 1);
  el("adesao-lojas-proxima").onclick = () => listarLojasAdesao(escolhaAdesao.pagina + 1);
  el("adesao-tentar").onclick = () => listarLojasAdesao(escolhaAdesao.pagina);
  el("adesao-outra-loja").onclick = () => {
    el("adesao-confirmacao").hidden = el("adesao-acompanhar").hidden = true;
    el("adesao-escolha").hidden = false;
    escolhaAdesao.loja = null;
    el("adesao-msg").textContent = "";
    el("adesao-titulo").textContent = "Escolha uma loja credenciada";
    el("adesao-titulo").focus();
  };
  dialogoAdesao.addEventListener("cancel", (evento) => {
    evento.preventDefault();
    if (!escolhaAdesao?.enviando) fecharAdesao();
  });
  enviarAdesao.onclick = async () => {
    const escolha = escolhaAdesao;
    if (!escolha?.loja || escolha.enviando) return;
    const msg = el("adesao-msg");
    escolha.enviando = true;
    enviarAdesao.disabled = el("adesao-outra-loja").disabled = el("adesao-fechar").disabled = true;
    msg.textContent = "Enviando solicitação…";
    try {
      await post("/tutor/adesoes", { planoCodigo: escolha.plano.codigo, lojaId: escolha.loja.id },
        AbortSignal.timeout(15000));
      if (escolhaAdesao === escolha && tutorId() === escolha.tutor) {
        fecharAdesao();
        location.hash = "minha-assinatura";
      }
    } catch (erro) {
      if (escolhaAdesao !== escolha) return;
      msg.textContent = erroTexto(erro);
      el("adesao-acompanhar").hidden = erro.codigo !== "SUBSCRIPTION_ALREADY_ACTIVE";
    } finally {
      escolha.enviando = false;
      if (!escolhaAdesao || escolhaAdesao === escolha) {
        enviarAdesao.disabled = el("adesao-outra-loja").disabled = el("adesao-fechar").disabled = false;
        if (escolhaAdesao === escolha) enviarAdesao.focus();
      }
    }
  };

  async function planos(signal) {
    const caixa = el("planos-tutor").querySelector(".plans");
    caixa.replaceChildren();
    el("planos-tentar").hidden = el("planos-acompanhar").hidden = true;
    const [lista, atual] = await Promise.all([api.listarPlanos(), assinaturaAtual(signal)]);
    if (signal.aborted) return;
    const acao = atual ? "" : '<button class="btn" type="button" data-assinar>Solicitar adesão na loja</button>';
    for (const plano of lista) {
      caixa.insertAdjacentHTML("beforeend", api.planoHtml(plano, acao, false));
      const botao = caixa.lastElementChild.querySelector("[data-assinar]");
      if (botao) botao.onclick = () => abrirAdesao(plano);
    }
    el("planos-acompanhar").hidden = !atual;
    const textoAtual = atual?.status === "AGUARDANDO_ATIVACAO" ? "Você já tem uma solicitação em andamento."
      : "Você já tem uma assinatura.";
    mensagem("planos-tutor", atual ? textoAtual : "");
  }

  async function historico(signal) {
    const lista = el("historico-lista");
    lista.replaceChildren();
    el("historico-anterior").disabled = el("historico-proxima").disabled = true;
    const query = new URLSearchParams({ page: pagina, size: 10 });
    if (el("historico-mes").value) query.set("mes", el("historico-mes").value);
    const dados = await json("/tutor/consumos?" + query, { signal });
    if (signal.aborted) return;
    for (const consumo of dados.itens) {
      const item = document.createElement("li");
      const status = consumo.status === "CANCELADO" ? "Cancelado" : "Validado";
      item.textContent = [dataHora.format(new Date(consumo.data)), consumo.loja, consumo.servico, status].join(" · ");
      lista.append(item);
    }
    el("historico-anterior").disabled = dados.page === 0;
    el("historico-proxima").disabled = dados.page + 1 >= dados.totalPaginas;
    mensagem("historico", dados.itens.length ? "" : "Nenhum voucher usado neste mês.");
  }

  const telas = { "minha-assinatura": assinatura, "planos-tutor": planos, historico };

  async function carregar() {
    leitura?.abort();
    const tela = location.hash.slice(1);
    const id = tutorId();
    const mudouSessao = id !== idSessao;
    if (mudouSessao || tela !== "planos-tutor") fecharAdesao();
    if (mudouSessao) {
      idSessao = id;
      pagina = 0;
      el("historico-mes").value = "";
    }
    if (mudouSessao || !id || tela !== "resgatar") {
      limparResgate();
      mensagem("resgatar", "");
    }
    if (!id) return;
    if (!Object.hasOwn(telas, tela)) return;
    const { signal } = (leitura = new AbortController());
    mensagem(tela, "Carregando…");
    try {
      await telas[tela](signal);
    } catch (erro) {
      if (signal.aborted) return;
      mensagem(tela, erroTexto(erro));
      if (tela === "planos-tutor") el("planos-tentar").hidden = false;
      if (tela === "minha-assinatura") el("assinatura-atualizar").hidden = false;
    }
  }

  async function acao(tela, executar) {
    const id = tutorId();
    if (!id) return;
    const atual = () => tutorId() === id && location.hash === "#" + tela;
    mensagem(tela, "Aguarde…");
    try {
      const concluir = await executar();
      if (atual()) concluir();
    } catch (erro) {
      if (atual()) mensagem(tela, erroTexto(erro));
    }
  }

  el("planos-tentar").onclick = carregar;
  el("assinatura-atualizar").onclick = carregar;
  el("cancelar-assinatura").addEventListener("click", async (event) => {
    if (!window.confirm("Cancelar a assinatura agora? O cancelamento é imediato.")) return;
    const botao = event.currentTarget;
    botao.disabled = true;
    await acao("minha-assinatura", async () => {
      await post("/tutor/assinatura/cancelar");
      return carregar;
    });
    botao.disabled = false;
  });

  const codigoManual = el("resgate-codigo");
  const fotoQr = el("resgate-foto");
  const videoQr = el("resgate-video");
  const confirmarResgate = el("resgate-confirmar");
  const outroCodigo = el("resgate-outro");
  const canvasQr = document.createElement("canvas");
  const errosResgate = {
    CHECKIN_EXPIRED: "O código expirou. Peça um novo ao estabelecimento.",
    CHECKIN_CANCELLED: "O estabelecimento cancelou este código. Peça um novo.",
    VOUCHER_ALREADY_USED: "Este código já foi utilizado. Peça outro ao estabelecimento.",
    QUOTA_EXHAUSTED: "Sem vouchers disponíveis neste mês. Confira sua assinatura.",
    SUBSCRIPTION_REQUIRED: "Você precisa de uma assinatura ativa. Confira sua assinatura."
  };
  let leituraQr;
  let dadosResgate;
  let enviandoResgate = false;

  function pararLeituraQr() {
    leituraQr?.abort();
    leituraQr = null;
    canvasQr.width = 0;
    el("resgate-video-painel").hidden = true;
  }

  function limparResgate() {
    pararLeituraQr();
    dadosResgate = null;
    el("resgate-previa").textContent = "";
    el("resgate-form").reset();
    fotoQr.value = "";
    el("resgate-confirmacao").hidden = true;
    el("resgate-entrada").hidden = false;
  }

  function revisarResgate(dados) {
    limparResgate();
    dadosResgate = dados;
    const previa = el("resgate-previa");
    previa.textContent = dados.codigo ?? dados.token.slice(0, 6) + "…" + dados.token.slice(-4);
    el("resgate-entrada").hidden = true;
    el("resgate-confirmacao").hidden = false;
    mensagem("resgatar", "");
    el("resgate-revisao").focus();
  }

  function decodificarQr(imagem, largura, altura, limite) {
    const escala = Math.min(1, limite / Math.max(largura, altura));
    canvasQr.width = Math.max(1, Math.round(largura * escala));
    canvasQr.height = Math.max(1, Math.round(altura * escala));
    const ctx = canvasQr.getContext("2d", { willReadFrequently: true });
    ctx.drawImage(imagem, 0, 0, canvasQr.width, canvasQr.height);
    const pixels = ctx.getImageData(0, 0, canvasQr.width, canvasQr.height);
    return window.jsQR(pixels.data, pixels.width, pixels.height)?.data;
  }

  function revisarQr(valor, foco) {
    pararLeituraQr();
    if (/^[A-Za-z0-9_-]{43}$/.test(valor)) {
      revisarResgate({ token: valor });
    } else {
      mensagem("resgatar", "Use um QR do Pet Pass gerado pelo estabelecimento.");
      foco.focus();
    }
  }

  async function lerCamera() {
    pararLeituraQr();
    const botao = el("resgate-camera");
    if (!navigator.mediaDevices?.getUserMedia) {
      mensagem("resgatar", "Câmera indisponível. Use HTTPS, escolha uma foto ou digite o código.");
      return;
    }
    const { signal } = (leituraQr = new AbortController());
    el("resgate-video-painel").hidden = false;
    el("resgate-parar").focus();
    mensagem("resgatar", "Aguardando a câmera…");
    const falha = () => {
      pararLeituraQr();
      mensagem("resgatar", "Não foi possível ler pela câmera. Tente de novo ou use uma foto.");
      botao.focus();
    };
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
      const parar = () => stream.getTracks().forEach(track => track.stop());
      if (signal.aborted) { parar(); return; }
      let quadro;
      signal.addEventListener("abort", () => {
        clearTimeout(quadro);
        parar();
        videoQr.srcObject = null;
      }, { once: true });
      videoQr.srcObject = stream;
      await videoQr.play();
      if (signal.aborted) return;
      mensagem("resgatar", "Aponte a câmera para o QR.");
      function lerQuadro() {
        try {
          const qr = videoQr.readyState >= 2 && videoQr.videoWidth &&
            decodificarQr(videoQr, videoQr.videoWidth, videoQr.videoHeight, 640);
          if (qr) revisarQr(qr, botao);
          else quadro = setTimeout(lerQuadro, 180);
        } catch { falha(); }
      }
      lerQuadro();
    } catch {
      if (!signal.aborted) falha();
    }
  }

  el("resgate-camera").addEventListener("click", lerCamera);
  el("resgate-parar").addEventListener("click", () => {
    pararLeituraQr();
    mensagem("resgatar", "");
    el("resgate-camera").focus();
  });
  fotoQr.addEventListener("change", async () => {
    const arquivo = fotoQr.files[0];
    fotoQr.value = "";
    if (!arquivo) return;
    pararLeituraQr();
    const { signal } = (leituraQr = new AbortController());
    mensagem("resgatar", "Lendo a foto…");
    try {
      const imagem = await createImageBitmap(arquivo);
      try {
        if (signal.aborted) return;
        const qr = decodificarQr(imagem, imagem.width, imagem.height, 1280);
        if (qr) revisarQr(qr, fotoQr);
        else mensagem("resgatar", "Nenhum QR encontrado. Escolha uma foto mais nítida ou digite o código.");
      } finally { imagem.close(); }
    } catch {
      if (!signal.aborted) mensagem("resgatar", "Não foi possível ler a foto. Escolha outra imagem ou digite o código.");
    }
  });
  codigoManual.addEventListener("input", () => {
    codigoManual.value = codigoManual.value.replace(/[^0-9]/g, "");
  });
  el("resgate-form").addEventListener("submit", event => {
    event.preventDefault();
    if (/^[0-9]{5}$/.test(codigoManual.value)) revisarResgate({ codigo: codigoManual.value });
  });
  outroCodigo.addEventListener("click", () => {
    limparResgate();
    mensagem("resgatar", "");
    el("resgate-camera").focus();
  });
  confirmarResgate.addEventListener("click", async () => {
    const dados = dadosResgate;
    if (!dados || enviandoResgate || !tutorId()) return;
    enviandoResgate = confirmarResgate.disabled = outroCodigo.disabled = true;
    mensagem("resgatar", "Confirmando resgate…");
    try {
      const resgate = await post("/tutor/check-ins/resgatar", dados);
      if (dados !== dadosResgate) return;
      limparResgate();
      mensagem("resgatar", resgate.status === "CANCELADO" ? "Este atendimento foi cancelado." :
        resgate.servico + " em " + resgate.loja + ". Vouchers restantes: " + resgate.cotaRestante + ".");
      el("resgate-camera").focus();
    } catch (erro) {
      if (dados === dadosResgate) mensagem("resgatar", errosResgate[erro.codigo] || erroTexto(erro));
    } finally {
      enviandoResgate = confirmarResgate.disabled = outroCodigo.disabled = false;
      if (dados === dadosResgate && document.activeElement === document.body) confirmarResgate.focus();
    }
  });
  window.addEventListener("pagehide", limparResgate);

  el("historico-mes").addEventListener("change", () => { pagina = 0; carregar(); });
  el("historico-anterior").addEventListener("click", () => { pagina -= 1; carregar(); });
  el("historico-proxima").addEventListener("click", () => { pagina += 1; carregar(); });
  window.addEventListener("hashchange", carregar);
  window.addEventListener("petpass:sessao", carregar);
})();
