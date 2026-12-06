(() => {
  const {api,localidade,texto} = PetPassRede;
  const $ = id => document.getElementById(id);
  const data = new Intl.DateTimeFormat("pt-BR",{dateStyle:"short",timeStyle:"short",timeZone:"America/Sao_Paulo"});
  const perfil = $("tutor-perfil-form");
  const local = localidade(perfil.querySelector("[data-localidade]"));
  const pet = $("pet-form");
  const relatorio = $("relatorio-form");
  const csv = $("relatorio-csv");
  const camposPet = ["nome","especie","raca","nascimento"];
  let petId, pagina = 0, linhasRelatorio = [], mesRelatorio;

  function msg(id,text) { $(id).textContent = text; }
  function preencher(root, linhas, montar) { root.replaceChildren(...linhas.map(montar)); }
  function ler(form, nomes) {
    return Object.fromEntries(nomes.map(n => [n,form.elements[n].value.trim() || null]));
  }
  function card() { const item = document.createElement("article"); item.className = "rede-item"; return item; }
  function botao(rotulo, acao) {
    const b = texto("button",rotulo); b.type = "button"; b.className = "btn ghost"; b.onclick = acao; return b;
  }

  function atendimento(a, cancelavel) {
    const item = card();
    item.append(texto("strong",a.servico),texto("p",[
      data.format(new Date(a.data)),a.tutor,a.status === "CANCELADO" ? "Cancelado" : "Validado"
    ].join(" · ")));
    if (cancelavel && a.status === "VALIDADO") {
      const motivo = document.createElement("input");
      motivo.setAttribute("aria-label","Motivo do cancelamento");
      motivo.placeholder = "Motivo do cancelamento"; motivo.maxLength = 200;
      const cancelar = botao("Cancelar atendimento", async () => {
        if (!motivo.value.trim()) { msg("atendimentos-msg","Informe o motivo."); motivo.focus(); return; }
        cancelar.disabled = true;
        try { await api("/estabelecimento/atendimentos/" + a.id + "/cancelar","POST",{motivo:motivo.value}); await atendimentos(); }
        catch (erro) { msg("atendimentos-msg",erro.message); cancelar.disabled = false; }
      });
      item.append(motivo,cancelar);
    }
    return item;
  }

  async function inicio() {
    msg("loja-inicio-msg","Carregando…"); msg("loja-numeros","");
    $("loja-recentes").replaceChildren();
    try {
      const [r,recentes] = await Promise.all([api("/estabelecimento/inicio"),api("/estabelecimento/atendimentos?size=5")]);
      msg("loja-numeros",r.checkinsHoje+" check-ins hoje · "+r.assinantesMes+" assinantes e "+r.vouchersMes+" vouchers no mês");
      preencher($("loja-recentes"),recentes.itens,x => atendimento(x,false));
      msg("loja-inicio-msg",recentes.itens.length ? "" : "Nenhum atendimento registrado.");
    } catch (erro) { msg("loja-inicio-msg",erro.message); }
  }

  async function atendimentos() {
    msg("atendimentos-msg","Carregando…");
    $("atendimentos-anterior").disabled = $("atendimentos-proxima").disabled = true;
    try {
      const r = await api("/estabelecimento/atendimentos?page=" + pagina);
      preencher($("atendimentos-lista"),r.itens,x => atendimento(x,true));
      $("atendimentos-anterior").disabled = r.page <= 0;
      $("atendimentos-proxima").disabled = r.page + 1 >= r.totalPaginas;
      msg("atendimentos-msg",r.itens.length ? "" : "Nenhum atendimento.");
    } catch (erro) { $("atendimentos-lista").replaceChildren(); msg("atendimentos-msg",erro.message); }
  }
  $("atendimentos-anterior").onclick = () => { pagina--; atendimentos(); };
  $("atendimentos-proxima").onclick = () => { pagina++; atendimentos(); };

  const dialogoAtivar = $("ativar-dialogo");
  const confirmarAtivacao = $("ativar-confirmar");
  let lojaSolicitacoes, paginaSolicitacoes = 0, consultaSolicitacoes = 0, ativacao;
  const situacoesAdesao = {
    AGUARDANDO_ATIVACAO: "Aguardando ativação",
    ATIVA: "Plano ativo",
    CANCELADA: "Cancelada"
  };

  function cartaoSolicitacao(pedido) {
    const item = texto("li", "");
    item.className = "adesao-item";
    const titulo = texto("h2", pedido.tutorNome);
    titulo.tabIndex = -1;
    const situacao = texto("p", situacoesAdesao[pedido.status] || pedido.status);
    item.append(titulo, texto("p", pedido.planoNome), situacao);
    if (pedido.status === "AGUARDANDO_ATIVACAO") {
      const ativar = botao("Ativar plano", () => {
        if (dialogoAtivar.open) return;
        ativacao = { pedido, situacao, ativar, titulo };
        msg("ativar-tutor", pedido.tutorNome);
        msg("ativar-plano", pedido.planoNome);
        msg("ativar-msg", "");
        confirmarAtivacao.disabled = $("ativar-voltar").disabled = false;
        dialogoAtivar.showModal();
      });
      ativar.setAttribute("aria-label", "Ativar plano de " + pedido.tutorNome);
      ativar.className = "btn";
      item.append(ativar);
    }
    return item;
  }

  async function solicitarPagina(pagina) {
    const consulta = ++consultaSolicitacoes;
    paginaSolicitacoes = pagina;
    const lista = $("solicitacoes-lista");
    const paginacao = $("solicitacoes-paginacao");
    const tentar = $("solicitacoes-tentar");
    lista.replaceChildren();
    paginacao.hidden = tentar.hidden = true;
    msg("solicitacoes-msg", "Carregando solicitações…");
    try {
      const dados = await api("/estabelecimento/adesoes?size=10&page=" + pagina);
      if (consulta !== consultaSolicitacoes) return;
      preencher(lista, dados.itens, cartaoSolicitacao);
      paginacao.hidden = dados.totalPaginas < 2;
      $("solicitacoes-anterior").disabled = pagina === 0;
      $("solicitacoes-proxima").disabled = pagina + 1 >= dados.totalPaginas;
      msg("solicitacoes-msg", dados.itens.length ? "" : "Nenhuma solicitação para esta unidade.");
    } catch (erro) {
      if (consulta !== consultaSolicitacoes) return;
      msg("solicitacoes-msg", erro instanceof TypeError ? "Sem conexão com o Pet Pass. Tente de novo." : erro.message);
      tentar.hidden = false;
    }
  }

  function fecharAtivacao() {
    ativacao = null;
    if (dialogoAtivar.open) dialogoAtivar.close();
  }

  $("solicitacoes-anterior").onclick = () => solicitarPagina(paginaSolicitacoes - 1);
  $("solicitacoes-proxima").onclick = () => solicitarPagina(paginaSolicitacoes + 1);
  $("solicitacoes-tentar").onclick = () => solicitarPagina(paginaSolicitacoes);
  $("ativar-voltar").onclick = fecharAtivacao;
  dialogoAtivar.addEventListener("cancel", (evento) => {
    evento.preventDefault();
    if (!ativacao?.enviando) fecharAtivacao();
  });
  confirmarAtivacao.onclick = async () => {
    const atual = ativacao;
    if (!atual || atual.enviando) return;
    atual.enviando = true;
    confirmarAtivacao.disabled = $("ativar-voltar").disabled = true;
    msg("ativar-msg", "Ativando plano…");
    try {
      await api("/estabelecimento/adesoes/" + atual.pedido.id + "/ativar", "POST");
      if (ativacao !== atual) return;
      fecharAtivacao();
      atual.situacao.textContent = situacoesAdesao.ATIVA;
      atual.ativar.remove();
      atual.titulo.focus();
      msg("solicitacoes-msg", "Plano ativo. Os vouchers foram liberados.");
    } catch (erro) {
      if (ativacao !== atual) return;
      msg("ativar-msg", erro instanceof TypeError ? "Sem conexão com o Pet Pass. Tente de novo." : erro.message);
      confirmarAtivacao.disabled = $("ativar-voltar").disabled = false;
      confirmarAtivacao.focus();
    } finally {
      atual.enviando = false;
    }
  };

  function mesAtual() {
    const partes = new Intl.DateTimeFormat("en-CA",{year:"numeric",month:"2-digit",timeZone:"America/Sao_Paulo"})
      .formatToParts(new Date());
    return partes.find(p => p.type === "year").value + "-" + partes.find(p => p.type === "month").value;
  }
  async function carregarRelatorio() {
    const mes = relatorio.elements.mes.value || mesAtual();
    relatorio.elements.mes.value = mes;
    msg("relatorio-msg","Carregando…"); csv.disabled = true;
    try {
      linhasRelatorio = await api("/estabelecimento/relatorio?mes=" + mes);
      mesRelatorio = mes;
      preencher($("relatorio-lista"),linhasRelatorio,l => texto("li",l.servico + " — " + l.quantidade));
      msg("relatorio-msg",linhasRelatorio.length ? "" : "Nenhum voucher validado neste mês.");
      csv.disabled = !linhasRelatorio.length;
    } catch (erro) { $("relatorio-lista").replaceChildren(); msg("relatorio-msg",erro.message); }
  }
  relatorio.onsubmit = e => { e.preventDefault(); carregarRelatorio(); };
  csv.onclick = () => {
    const linhas = linhasRelatorio.map(l => '"' + l.servico.replaceAll('"','""') + '";' + l.quantidade);
    const url = URL.createObjectURL(new Blob(["\ufeffServiço;Quantidade\r\n" + linhas.join("\r\n")],{type:"text/csv;charset=utf-8"}));
    const a = document.createElement("a"); a.href = url; a.download = "petpass-" + mesRelatorio + ".csv"; a.click();
    setTimeout(() => URL.revokeObjectURL(url),0);
  };

  async function carregarPerfil() {
    msg("tutor-perfil-msg","Carregando…");
    try {
      const r = await api("/tutor/perfil");
      perfil.elements.nome.value = r.nome; perfil.elements.telefone.value = r.telefone || "";
      local.preencher(r.uf,r.cidade,r.municipioIbge);
      msg("tutor-perfil-msg","");
    } catch (erro) { msg("tutor-perfil-msg",erro.message); }
  }
  perfil.onsubmit = async e => {
    e.preventDefault();
    try {
      await api("/tutor/perfil","PUT",{...ler(perfil,["nome","telefone"]),...local.ler()});
      msg("tutor-perfil-msg","Perfil salvo.");
    } catch (erro) { msg("tutor-perfil-msg",erro.message); }
  };

  const pesoPet = pet.elements.pesoKg;
  const arquivoPet = $("pet-foto");
  const previaPet = $("pet-previa");
  const removerFotoPet = $("pet-remover-foto");
  let edicaoPet = 0, envioPet = false, fotoSalva = false, removerFoto = false;
  let urlPrevia, urlFotoSalva, carregarPrevia, buscaPets, donoPets;
  const urlsCartoes = new Set();

  function mostrarPreviaPet() {
    if (urlPrevia) URL.revokeObjectURL(urlPrevia);
    urlPrevia = arquivoPet.files[0] ? URL.createObjectURL(arquivoPet.files[0]) : null;
    const src = urlPrevia || (!removerFoto && urlFotoSalva);
    previaPet.hidden = !src;
    if (src) previaPet.src = src;
    else previaPet.removeAttribute("src");
    removerFotoPet.hidden = !fotoSalva && !urlPrevia;
    removerFotoPet.textContent = removerFoto && !urlPrevia ? "Manter foto atual" : "Remover foto";
  }

  function limparPet() {
    edicaoPet++;
    carregarPrevia?.abort();
    if (urlFotoSalva) URL.revokeObjectURL(urlFotoSalva);
    urlFotoSalva = null;
    petId = null;
    fotoSalva = removerFoto = false;
    pet.reset();
    pesoPet.setCustomValidity("");
    msg("pet-form-msg", "");
    $("pet-gravar").textContent = "Adicionar";
    $("pet-abort").hidden = true;
    mostrarPreviaPet();
  }

  $("pet-abort").onclick = limparPet;
  pesoPet.oninput = () => pesoPet.setCustomValidity("");
  arquivoPet.onchange = () => {
    const arquivo = arquivoPet.files[0];
    if (arquivo && (!["image/jpeg", "image/png"].includes(arquivo.type) || arquivo.size > 2 * 1024 * 1024)) {
      arquivoPet.value = "";
      msg("pet-form-msg", "Escolha uma foto JPEG ou PNG de até 2 MB.");
    } else {
      if (arquivo) removerFoto = false;
      msg("pet-form-msg", "");
    }
    mostrarPreviaPet();
  };
  removerFotoPet.onclick = () => {
    if (arquivoPet.files[0]) {
      arquivoPet.value = "";
      removerFoto = fotoSalva;
    } else removerFoto = !removerFoto;
    mostrarPreviaPet();
    msg("pet-form-msg", removerFoto ? "A foto será removida ao salvar." : "");
    if (removerFotoPet.hidden) arquivoPet.focus();
  };

  async function fotoDoPet(id, opcoes) {
    const resposta = await PetPassApi.request("/tutor/pets/" + id + "/foto", opcoes);
    if (!resposta.ok) {
      const erro = await resposta.json().catch(() => ({}));
      throw new Error(erro.detail || "Não foi possível atualizar a foto. Tente novamente.");
    }
    return resposta;
  }

  async function preencherFoto(img, id, signal, registrarUrl) {
    const resposta = await fotoDoPet(id, {signal});
    const blob = await resposta.blob();
    if (signal.aborted) return;
    const url = URL.createObjectURL(blob);
    registrarUrl(url);
    if (img) {
      img.src = url;
      img.hidden = false;
    } else mostrarPreviaPet();
  }

  function editarPet(p) {
    if (envioPet) return;
    limparPet();
    petId = p.id;
    fotoSalva = p.temFoto;
    for (const campo of camposPet) pet.elements[campo].value = p[campo] ?? "";
    pesoPet.value = p.pesoKg == null ? "" : String(p.pesoKg).replace(".", ",");
    $("pet-gravar").textContent = "Salvar";
    $("pet-abort").hidden = false;
    pet.elements.nome.focus();
    mostrarPreviaPet();
    if (fotoSalva) {
      const {signal} = (carregarPrevia = new AbortController());
      preencherFoto(null, p.id, signal, url => { urlFotoSalva = url; }).catch(() => {
        if (!signal.aborted && !arquivoPet.files[0]) msg("pet-form-msg", "Não foi possível mostrar a foto atual.");
      });
    }
  }

  function liberarFotosDosCartoes() {
    for (const url of urlsCartoes) URL.revokeObjectURL(url);
    urlsCartoes.clear();
  }

  async function carregarPets() {
    buscaPets?.abort();
    const {signal} = (buscaPets = new AbortController());
    msg("pet-msg","Carregando…");
    try {
      const lista = await api("/tutor/pets");
      if (signal.aborted) return;
      liberarFotosDosCartoes();
      preencher($("pet-lista"),lista,p => {
        const item = card();
        if (p.temFoto) {
          const img = document.createElement("img");
          img.alt = "Foto de " + p.nome;
          img.width = img.height = 96;
          img.hidden = true;
          img.className = "pet-foto-cartao";
          item.append(img);
          preencherFoto(img, p.id, signal, url => urlsCartoes.add(url)).catch(() => {});
        }
        const peso = p.pesoKg == null ? null : String(p.pesoKg).replace(".", ",") + "\u00a0kg";
        item.append(texto("strong",p.nome),texto("p",[p.especie,p.raca,p.nascimento,peso].filter(Boolean).join(" · ")));
        item.append(botao("Editar",() => editarPet(p)),botao("Excluir",async () => {
          if (envioPet || !confirm("Excluir " + p.nome + "?")) return;
          try { await api("/tutor/pets/" + p.id,"DELETE"); if (petId === p.id) limparPet(); await carregarPets(); }
          catch (erro) { msg("pet-msg",erro.message); }
        }));
        return item;
      });
      msg("pet-msg",lista.length ? "" : "Você ainda não cadastrou um pet.");
    } catch (erro) {
      if (!signal.aborted) msg("pet-msg",erro.message);
    }
  }

  pet.onsubmit = async e => {
    e.preventDefault();
    if (envioPet) return;
    const entrada = pesoPet.value.trim().replace(",", ".");
    const pesoKg = entrada ? Number(entrada) : null;
    if (entrada && (!/^(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?$/i.test(entrada) || !Number.isFinite(pesoKg) || pesoKg <= 0)) {
      pesoPet.setCustomValidity("Informe um peso maior que zero, como 4,5 kg.");
      pesoPet.reportValidity();
      return;
    }
    const edicao = edicaoPet;
    const arquivo = arquivoPet.files[0];
    const dados = {...ler(pet,camposPet), pesoKg};
    let cadastroSalvo = false;
    envioPet = $("pet-campos").disabled = true;
    msg("pet-form-msg", "Salvando…");
    try {
      const salvo = await api("/tutor/pets" + (petId ? "/" + petId : ""), petId ? "PUT" : "POST", dados);
      if (edicao !== edicaoPet) return;
      cadastroSalvo = true;
      petId = salvo.id;
      if (arquivo) {
        const corpo = new FormData();
        corpo.append("arquivo", arquivo);
        await fotoDoPet(petId, {method:"PUT",body:corpo});
      } else if (removerFoto) await fotoDoPet(petId, {method:"DELETE"});
      if (edicao !== edicaoPet) return;
      limparPet();
      msg("pet-form-msg", "Pet salvo.");
      await carregarPets();
    } catch (erro) {
      if (edicao !== edicaoPet) return;
      if (cadastroSalvo) {
        $("pet-gravar").textContent = "Salvar";
        $("pet-abort").hidden = false;
        await carregarPets();
        if (edicao !== edicaoPet) return;
      }
      msg("pet-form-msg", cadastroSalvo ? "Cadastro salvo. Erro na foto: " + erro.message : erro.message);
    } finally {
      envioPet = $("pet-campos").disabled = false;
    }
  };

  for (const b of document.querySelectorAll("[data-remover-imagem]")) {
    b.onclick = async () => {
      const tipo = b.dataset.removerImagem;
      if (!confirm("Remover " + tipo + "?")) return;
      try { await api("/estabelecimento/" + tipo,"DELETE"); PetPassApi.carregarLoja(); }
      catch (erro) { msg("perfil-dados-msg",erro.message); }
    };
  }

  const telas = {inicio,relatorios:carregarRelatorio,atendimentos,"perfil-tutor":carregarPerfil,pets:carregarPets};
  function atualizar() {
    const rota = location.hash.slice(1);
    const usuario = PetPassAuth.estado.usuario;
    const papel = usuario?.papel;
    const unidade = rota === "solicitacoes-adesao" && papel === "LOJISTA" ? PetPassAuth.estado.loja?.id : null;
    if (unidade !== lojaSolicitacoes) {
      lojaSolicitacoes = unidade;
      consultaSolicitacoes++;
      fecharAtivacao();
      $("solicitacoes-lista").replaceChildren();
      $("solicitacoes-tentar").hidden = $("solicitacoes-paginacao").hidden = true;
      msg("solicitacoes-msg", "");
      if (unidade) solicitarPagina(0);
    }
    const dono = rota === "pets" && papel === "TUTOR" ? usuario.id : null;
    if (dono !== donoPets) {
      donoPets = dono;
      buscaPets?.abort();
      liberarFotosDosCartoes();
      $("pet-lista").replaceChildren();
      limparPet();
    }
    if ((["inicio","relatorios","atendimentos"].includes(rota) && papel === "LOJISTA") ||
        (["perfil-tutor","pets"].includes(rota) && papel === "TUTOR")) telas[rota]();
  }
  window.addEventListener("hashchange",atualizar);
  window.addEventListener("petpass:sessao",atualizar);
  atualizar();
})();
