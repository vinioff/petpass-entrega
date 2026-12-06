(() => {
  const $ = id => document.getElementById(id);
  const ufs = "AC AL AP AM BA CE DF ES GO MA MT MS MG PA PB PR PE PI RJ RN RS RO RR SC SP SE TO".split(" ");
  const categorias = {PET_SHOP:"Pet shop", CLINICA:"Clínica veterinária", BANHO_E_TOSA:"Banho e tosa", HOTEL_PET:"Hotel pet"};
  const municipais = new Map();
  const estados = new WeakMap();
  const lojasNoMapa = new Map();
  const formatoDistancia = new Intl.NumberFormat("pt-BR", {style:"unit", unit:"kilometer", maximumFractionDigits:1});
  const desenhoPino = `<svg viewBox="0 0 44 50" width="44" height="50" aria-hidden="true" focusable="false">
    <path class="pino-contorno" d="M22 4a17 17 0 0 1 17 17c0 12-17 25-17 25S5 33 5 21A17 17 0 0 1 22 4Z"/>
    <path class="pino-corpo" d="M22 4a17 17 0 0 1 17 17c0 12-17 25-17 25S5 33 5 21A17 17 0 0 1 22 4Z"/>
    <g class="pino-pata" transform="translate(10 10)">
      <ellipse cx="5" cy="11" rx="2.2" ry="3" transform="rotate(-18 5 11)"/><ellipse cx="9.2" cy="6" rx="2.2" ry="3"/>
      <ellipse cx="14.8" cy="6" rx="2.2" ry="3"/><ellipse cx="19" cy="11" rx="2.2" ry="3" transform="rotate(18 19 11)"/>
      <path d="M12 11c-3.3 0-6 3-6 5.8 0 2 1.4 3.2 3 3.2 1.2 0 2-.6 3-.6s1.8.6 3 .6c1.6 0 3-1.2 3-3.2 0-2.8-2.7-5.8-6-5.8z"/>
    </g>
  </svg>`;
  let mapa, marcadores, popupMapa, selecionada, mini, posicao, buscaAtual = 0, detalheAtual = 0;

  function estado(titulo, mensagem) {
    $("estado-titulo").textContent = titulo;
    $("estado-msg").textContent = mensagem;
    location.hash = "estado";
  }

  async function api(path, method = "GET", data) {
    const response = await PetPassApi.request(path, {
      method, ...(data === undefined ? {} : {headers:{"Content-Type":"application/json"}, body:JSON.stringify(data)})
    });
    const json = await response.json().catch(() => ({}));
    if (response.ok) return json;
    if (response.status === 401 && PetPassAuth.estado.usuario) {
      PetPassAuth.sair();
      estado("Sessão expirada", "Entre novamente para continuar.");
    }
    throw Object.assign(new Error(json.detail || "Não foi possível concluir. Tente novamente."), {
      status: response.status, code: json.code
    });
  }

  async function externo(url) {
    const r = await fetch(url, {signal:AbortSignal.timeout(6500)});
    if (!r.ok) throw new Error("Serviço indisponível");
    return r.json();
  }

  function municipios(uf) {
    if (!municipais.has(uf)) {
      const chave = "petpass-ibge-" + uf;
      const promise = (async () => {
        try {
          const emCache = JSON.parse(localStorage.getItem(chave));
          if (emCache?.length) return emCache;
        } catch {}
        const lista = await externo("https://servicodados.ibge.gov.br/api/v1/localidades/estados/" + uf + "/municipios");
        try { localStorage.setItem(chave, JSON.stringify(lista)); } catch {}
        return lista;
      })().catch(error => { municipais.delete(uf); throw error; });
      municipais.set(uf, promise);
    }
    return municipais.get(uf);
  }

  function localidade(root) {
    if (estados.has(root)) return estados.get(root);
    root.innerHTML = '<label>UF <select name="uf"><option value="">Selecione</option></select></label>' +
      '<label>Cidade <input name="cidade" maxlength="120" autocomplete="off"></label><datalist></datalist>' +
      '<small role="status" data-ibge></small>';
    const uf = root.querySelector("select");
    const cidade = root.querySelector("input");
    const lista = root.querySelector("datalist");
    lista.id = "cidades-" + document.querySelectorAll("datalist").length;
    cidade.setAttribute("list", lista.id);
    const msg = root.querySelector("[data-ibge]");
    for (const sigla of ufs) uf.add(new Option(sigla, sigla));
    let dados = [], conhecido, sequencia = 0;
    async function carregar(valor, codigo) {
      const seq = ++sequencia;
      cidade.value = valor || "";
      conhecido = codigo ? {nome: cidade.value, uf: uf.value, id: codigo} : null;
      dados = []; lista.replaceChildren(); msg.textContent = "";
      if (!uf.value) return;
      try {
        const recebidos = await municipios(uf.value);
        if (seq !== sequencia) return;
        dados = recebidos;
        for (const item of dados) lista.append(new Option(item.nome, item.nome));
      } catch {
        if (seq === sequencia) msg.textContent = "IBGE indisponível. Digite a cidade.";
      }
    }
    uf.addEventListener("change", () => carregar(""));
    const atual = {
      uf, cidade,
      preencher(sigla, nome, codigo) { uf.value = sigla || ""; return carregar(nome, codigo); },
      ler() {
        const nome = cidade.value.trim();
        const corresponde = dados.find(item => item.nome.toLocaleLowerCase("pt-BR") === nome.toLocaleLowerCase("pt-BR"));
        return {
          uf: uf.value || null, cidade: nome || null,
          municipioIbge: corresponde?.id ?? (conhecido?.nome === nome && conhecido.uf === uf.value ? conhecido.id : null)
        };
      }
    };
    estados.set(root, atual);
    return atual;
  }

  function novoMapa(elemento, zoom = 4, coordenadas = [-14,-52]) {
    const instance = L.map(elemento, {scrollWheelZoom:false, zoomControl:false}).setView(coordenadas, zoom);
    L.control.zoom({zoomInTitle:"Aproximar", zoomOutTitle:"Afastar"}).addTo(instance);
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom:19, attribution:'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'
    }).addTo(instance);
    return instance;
  }

  const campos = {cep:"CEP", endereco:"Rua, número e complemento", bairro:"Bairro", telefone:"Telefone"};
  const maximos = {cep:9,endereco:255,bairro:120,telefone:20};

  function lojaFormulario(root) {
    root.innerHTML = '<div data-localidade></div><div data-campos></div><div class="rede-acoes">' +
      '<button class="btn ghost" type="button" data-cep>Buscar CEP</button>' +
      '<button class="btn ghost" type="button" data-endereco>Usar o endereço acima</button>' +
      '<button class="btn ghost" type="button" data-limpar-pino>Remover pino</button></div>' +
      '<p data-loja-msg role="status"></p><p data-pino-teclado class="sr">' +
      'Use as setas para mover o mapa e Enter para colocar o pino no centro.</p>' +
      '<div class="mapa-box mapa-pino" data-pino role="region" aria-label="Posição da loja no mapa" ' +
      'aria-keyshortcuts="Enter"></div>';
    const local = localidade(root.querySelector("[data-localidade]"));
    const inputs = {};
    const msg = root.querySelector("[data-loja-msg]");
    const elementoMapa = root.querySelector("[data-pino]");
    const teclado = root.querySelector("[data-pino-teclado]");
    teclado.id = root.id + "-pino-teclado";
    elementoMapa.setAttribute("aria-describedby", teclado.id);
    let editor, pino, revisaoPino = 0;
    let horario = null, descricao = null, latitude = null, longitude = null;
    for (const [campo, rotulo] of Object.entries(campos)) {
      const label = document.createElement("label");
      const input = document.createElement("input");
      input.name = campo;
      input.maxLength = maximos[campo];
      input.autocomplete = {cep:"postal-code", endereco:"street-address", bairro:"off", telefone:"tel"}[campo];
      if (campo === "cep") input.inputMode = "numeric";
      if (campo === "telefone") input.type = "tel";
      label.append(rotulo, input); root.querySelector("[data-campos]").append(label);
      inputs[campo] = input;
    }
    function atualizarPino(centralizar = false) {
      const temPino = latitude != null && longitude != null;
      if (editor) {
        if (temPino) {
          const ponto = [latitude, longitude];
          if (!pino) {
            pino = L.marker(ponto,{draggable:true}).addTo(editor);
            pino.on("dragend", () => { const p = pino.getLatLng(); marcar(p.lat, p.lng); });
          } else pino.setLatLng(ponto);
          if (centralizar) editor.setView(ponto,16);
        } else if (pino) {
          pino.remove();
          pino = null;
        }
      }
      msg.textContent = temPino
        ? "Pino definido. Clique no mapa ou arraste o pino para ajustar."
        : "Clique no mapa para marcar o pino. Sem pino, a loja não aparece no mapa.";
    }
    function marcar(lat, lng, centralizar = false) {
      revisaoPino++;
      latitude = Number(Number(lat).toFixed(6));
      longitude = Number(Number(lng).toFixed(6));
      atualizarPino(centralizar);
    }
    function prepararMapa() {
      if (root.hidden || !root.offsetWidth || !window.L) return;
      if (!editor) {
        editor = novoMapa(elementoMapa);
        editor.on("click", e => marcar(e.latlng.lat, e.latlng.lng));
        elementoMapa.addEventListener("keydown", event => {
          if (event.target !== elementoMapa || event.key !== "Enter") return;
          event.preventDefault();
          const centro = editor.getCenter();
          marcar(centro.lat, centro.lng);
        });
        atualizarPino(true);
      }
      editor.invalidateSize();
    }
    root.querySelector("[data-limpar-pino]").onclick = () => {
      revisaoPino++;
      latitude = longitude = null;
      atualizarPino();
    };
    root.querySelector("[data-cep]").onclick = async event => {
      const btn = event.currentTarget;
      const cep = inputs.cep.value.replace(/\D/g,"");
      if (cep.length !== 8) { msg.textContent = "Informe 8 dígitos de CEP."; return; }
      btn.disabled = true; msg.textContent = "Buscando CEP…";
      try {
        let dados;
        try {
          const v = await externo("https://viacep.com.br/ws/" + cep + "/json/");
          if (v.erro) throw new Error();
          dados = {rua:v.logradouro,bairro:v.bairro,cidade:v.localidade,uf:v.uf,id:Number(v.ibge)||null};
        } catch {
          const v = await externo("https://brasilapi.com.br/api/cep/v1/" + cep);
          dados = {rua:v.street,bairro:v.neighborhood,cidade:v.city,uf:v.state};
        }
        if (dados.rua) inputs.endereco.value = dados.rua;
        if (dados.bairro) inputs.bairro.value = dados.bairro;
        await local.preencher(dados.uf,dados.cidade,dados.id);
        msg.textContent = "CEP encontrado. Complete o número e ajuste o pino.";
      } catch { msg.textContent = "CEP indisponível. Preencha os campos manualmente."; }
      finally { btn.disabled = false; }
    };
    root.querySelector("[data-endereco]").onclick = async event => {
      const btn = event.currentTarget;
      const endereco = [inputs.endereco.value,inputs.bairro.value,local.cidade.value,local.uf.value,inputs.cep.value].filter(Boolean).join(", ");
      if (!inputs.endereco.value.trim()) { msg.textContent = "Preencha o endereço para buscar."; return; }
      const revisao = revisaoPino;
      btn.disabled = true; msg.textContent = "Localizando…";
      try {
        const ponto = await api("/mapa/geocodificar","POST",{endereco});
        if (revisao === revisaoPino) marcar(ponto.latitude,ponto.longitude,true);
      } catch (erro) {
        if (revisao === revisaoPino) msg.textContent = erro.message + " O pino manual continua disponível.";
      }
      finally { btn.disabled = false; }
    };
    const edicao = {
      ler() {
        const dados = local.ler();
        for (const [campo,input] of Object.entries(inputs)) dados[campo] = input.value.trim() || null;
        if (dados.cep) dados.cep = dados.cep.replace(/\D/g,"");
        return {...dados, horario, descricao, latitude, longitude};
      },
      preencher(dados) {
        local.preencher(dados.uf,dados.cidade,dados.municipioIbge);
        for (const [campo,input] of Object.entries(inputs)) input.value = dados[campo] ?? "";
        revisaoPino++;
        horario = dados.horario ?? null;
        descricao = dados.descricao ?? null;
        latitude = dados.latitude ?? null;
        longitude = dados.longitude ?? null;
        atualizarPino(true);
      },
      prepararMapa
    };
    atualizarPino();
    return edicao;
  }

  function texto(tag, value) { const el = document.createElement(tag); el.textContent = value; return el; }
  function imagem(url, classe) {
    const img = document.createElement("img"); img.src = url; img.alt = ""; img.className = classe; return img;
  }
  function link(rotulo, href) { const a = texto("a",rotulo); a.href = href; a.className = "btn ghost"; return a; }
  function linkLoja(id, nome) {
    const url = new URL(location.href);
    url.searchParams.set("loja",id); url.hash = "loja-publica";
    const abrir = link("Ver loja", url.href);
    abrir.setAttribute("aria-label", "Ver loja " + nome);
    // A navegação no mesmo documento conserva os filtros do mapa.
    abrir.addEventListener("click", event => {
      if (event.button || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
      event.preventDefault();
      const atual = new URL(location.href);
      atual.searchParams.set("loja",id);
      history.replaceState({}, "", atual);
      location.hash = url.hash;
    });
    return abrir;
  }

  function card(loja) {
    const item = document.createElement("article"); item.className = "rede-item mapa-card";
    const midia = document.createElement("div"); midia.className = "mapa-midia";
    const marca = document.createElement("span");
    marca.className = "mark";
    marca.setAttribute("aria-hidden","true");
    midia.append(marca);
    if (loja.logoUrl || loja.capaUrl) {
      const foto = imagem(loja.logoUrl || loja.capaUrl, "mapa-foto");
      foto.width = foto.height = 72;
      foto.loading = "lazy";
      foto.addEventListener("error", () => {
        if (loja.logoUrl && loja.capaUrl && foto.getAttribute("src") === loja.logoUrl) foto.src = loja.capaUrl;
        else foto.remove();
      });
      midia.append(foto);
    }
    const dados = document.createElement("div"); dados.className = "mapa-card-dados";
    const titulo = document.createElement("h2");
    const botao = texto("button",loja.nome);
    botao.type = "button"; botao.className = "mapa-selecionar";
    botao.setAttribute("aria-pressed","false");
    botao.addEventListener("click", () => selecionarLoja(loja.id, true));
    titulo.append(botao);
    dados.append(titulo,texto("p",categorias[loja.categoria] || loja.categoria));
    const local = [loja.cidade,loja.uf].filter(Boolean).join(" / ");
    if (local) dados.append(texto("p",local));
    if (loja.distanciaKm != null) dados.append(texto("p",formatoDistancia.format(loja.distanciaKm)));
    dados.append(linkLoja(loja.id,loja.nome));
    item.append(midia,dados);
    return {item,botao};
  }

  function destacarLoja(ponto, ativo) {
    ponto.item.classList.toggle("mapa-card-ativo", ativo);
    ponto.botao.setAttribute("aria-pressed", String(ativo));
    const pino = ponto.marcador?.getElement();
    pino?.classList.toggle("mapa-pino-ativo", ativo);
    pino?.setAttribute("aria-pressed", String(ativo));
    ponto.marcador?.setZIndexOffset(ativo ? 1000 : 0);
  }

  function selecionarLoja(id, peloCartao) {
    const ponto = lojasNoMapa.get(id);
    if (selecionada) destacarLoja(selecionada, false);
    selecionada = ponto;
    destacarLoja(ponto, true);
    if (!ponto.marcador) return;
    const local = ponto.marcador.getLatLng();
    if (peloCartao) {
      mapa.invalidateSize({pan:false});
      mapa.setView(local, mapa.getZoom(), {reset:true});
    }
    else if (window.matchMedia("(min-width: 761px)").matches) ponto.item.scrollIntoView({block:"nearest"});
    const nome = ponto.botao.textContent;
    const resumo = document.createElement("div");
    resumo.append(texto("div",nome),linkLoja(id,nome));
    popupMapa.setLatLng(local).setContent(resumo).openOn(mapa);
  }

  const filtro = $("mapa-filtros");
  const cidadeMapa = localidade(filtro.querySelector("[data-localidade]"));
  async function buscarMapa() {
    const seq = ++buscaAtual;
    if (!mapa && window.L) {
      mapa = novoMapa($("mapa-pinos"));
      marcadores = L.layerGroup().addTo(mapa);
      popupMapa = L.popup({offset:[0,-36], maxWidth:220, closeButton:false});
    }
    mapa?.invalidateSize();
    const {uf,cidade} = cidadeMapa.ler();
    const params = new URLSearchParams();
    if (uf) params.set("uf",uf);
    if (cidade) params.set("cidade",cidade);
    if (filtro.elements.categoria.value) params.set("categoria",filtro.elements.categoria.value);
    if (posicao) { params.set("lat",posicao.latitude); params.set("lng",posicao.longitude); params.set("raioKm",filtro.elements.raio.value || "25"); }
    $("mapa-msg").textContent = "Carregando lojas…";
    $("mapa-lista").replaceChildren();
    mapa?.closePopup();
    marcadores?.clearLayers();
    lojasNoMapa.clear();
    selecionada = null;
    try {
      const resposta = await PetPassApi.request("/mapa?" + params);
      if (!resposta.ok) throw new Error("Não foi possível carregar o mapa.");
      const lojas = await resposta.json();
      if (seq !== buscaAtual) return;
      $("mapa-msg").textContent = lojas.length ? lojas.length + " loja(s) encontrada(s)." : "Nenhuma loja encontrada.";
      if (resposta.headers.get("X-Resultados-Truncados") === "true")
        $("mapa-msg").textContent = "Mostrando as primeiras 500 lojas. Refine os filtros para ver as demais.";
      const lista = document.createDocumentFragment();
      const icon = mapa && L.divIcon({className:"mapa-pino-loja", html:desenhoPino, iconSize:[44,50], iconAnchor:[22,46]});
      for (const loja of lojas) {
        const ponto = card(loja);
        lojasNoMapa.set(loja.id,ponto);
        lista.append(ponto.item);
        if (!marcadores) continue;
        ponto.marcador = L.marker([loja.latitude,loja.longitude], {icon, title:loja.nome}).addTo(marcadores);
        ponto.marcador.on("click", () => selecionarLoja(loja.id, false));
        const pino = ponto.marcador.getElement();
        pino.setAttribute("aria-label",loja.nome);
        pino.setAttribute("aria-pressed","false");
        pino.addEventListener("keydown", evento => {
          if (evento.key !== "Enter" && evento.key !== " ") return;
          evento.preventDefault();
          evento.stopPropagation();
          selecionarLoja(loja.id, false);
        });
      }
      $("mapa-lista").append(lista);
      mapa?.invalidateSize({pan:false});
      if (mapa && lojas.length === 1) mapa.setView([lojas[0].latitude,lojas[0].longitude], 15, {animate:false});
      if (mapa && lojas.length > 1) mapa.fitBounds(lojas.map(loja => [loja.latitude,loja.longitude]),{padding:[38,48],maxZoom:15,animate:false});
    } catch (erro) { if (seq === buscaAtual) $("mapa-msg").textContent = erro.message; }
  }
  filtro.onsubmit = event => { event.preventDefault(); buscarMapa(); };
  $("mapa-geo").onclick = () => {
    if (!navigator.geolocation) { $("mapa-msg").textContent = "Localização indisponível. Use os filtros."; return; }
    if (!confirm("Permitir enviar sua localização à API Pet Pass para buscar lojas próximas?")) return;
    navigator.geolocation.getCurrentPosition(p => { posicao = p.coords; $("mapa-remover-geo").hidden = false; buscarMapa(); },
      () => { $("mapa-msg").textContent = "Localização indisponível. Use os filtros."; }, {timeout:7000});
  };
  $("mapa-remover-geo").onclick = () => { posicao = null; $("mapa-remover-geo").hidden = true; buscarMapa(); };

  async function detalhe() {
    const seq = ++detalheAtual;
    const root = $("loja-publica-dados");
    const titulo = $("loja-publica-titulo");
    const msg = $("loja-publica-msg");
    const tentar = $("loja-publica-tentar");
    const minimapa = $("loja-publica-mini");
    root.replaceChildren();
    mini?.remove(); mini = null;
    minimapa.hidden = true;
    tentar.hidden = true;
    titulo.textContent = "Parceiro";
    const id = new URL(location.href).searchParams.get("loja");
    if (!id) { msg.textContent = "Escolha uma loja no mapa."; return; }
    msg.textContent = "Carregando loja…";
    try {
      const resposta = await PetPassApi.request("/mapa/" + encodeURIComponent(id), {signal:AbortSignal.timeout(10000)});
      if (!resposta.ok) throw Object.assign(new Error(), {status:resposta.status});
      const loja = await resposta.json();
      if (seq !== detalheAtual || location.hash !== "#loja-publica") return;
      if (!loja || loja.id !== id.toLowerCase() || typeof loja.nome !== "string" || !loja.nome.trim()) throw new Error();
      titulo.textContent = loja.nome;
      if (loja.capaUrl) root.append(imagem(loja.capaUrl,"rede-capa"));
      if (loja.logoUrl) root.append(imagem(loja.logoUrl,"rede-logo"));
      const endereco = [loja.endereco,loja.bairro,loja.cidade,loja.uf,loja.cep].filter(Boolean).join(" · ");
      if (endereco) root.append(texto("p",endereco));
      for (const value of [loja.descricao,loja.horario,loja.telefone]) if (value) root.append(texto("p",value));
      const telefone = String(loja.telefone ?? "").replace(/[^+\d]/g,"");
      const {latitude,longitude} = loja;
      if (Number.isFinite(latitude) && Number.isFinite(longitude) && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180) {
        const waze = link("Ir com Waze","https://waze.com/ul?ll=" + latitude + "," + longitude + "&navigate=yes");
        waze.target = "_blank"; waze.rel = "noopener"; root.append(waze);
        if (window.L) {
          minimapa.hidden = false;
          mini = novoMapa(minimapa,15,[latitude,longitude]);
          L.marker([latitude,longitude]).addTo(mini);
        }
      }
      if (telefone) root.append(link("Ligar","tel:" + telefone));
      msg.textContent = "";
    } catch (erro) {
      if (seq !== detalheAtual || location.hash !== "#loja-publica") return;
      msg.textContent = erro.status === 404 ? "Esta loja não está disponível no mapa." : "Não foi possível carregar esta loja.";
      tentar.hidden = false;
    }
  }
  $("loja-publica-tentar").onclick = detalhe;

  const cadastro = lojaFormulario($("cadastro-dados-loja"));
  const perfilRoot = $("perfil-dados-loja");
  const salvarPerfil = perfilRoot.querySelector('button[type="submit"]');
  const perfil = lojaFormulario(perfilRoot.querySelector("[data-dados-loja]"));
  const cadastroPapel = $("c-papel");
  cadastroPapel.addEventListener("change", () => requestAnimationFrame(cadastro.prepararMapa));
  perfilRoot.onsubmit = async event => {
    event.preventDefault();
    if (salvarPerfil.disabled) return;
    const mensagem = $("perfil-dados-msg"); mensagem.textContent = "Salvando…";
    try {
      await api("/estabelecimento","PUT",perfil.ler());
      await PetPassAuth.sincronizar();
      mensagem.textContent = "Dados salvos.";
    } catch (erro) { mensagem.textContent = erro.message; }
  };

  const filaAdmin = $("admin-fila");
  let consultaAdmin = 0;

  async function decidirLoja(loja, item, erroItem, acao, motivo) {
    if (filaAdmin.disabled) return;
    const foco = document.activeElement;
    filaAdmin.disabled = true;
    erroItem.textContent = "Enviando…";
    $("admin-resultado").textContent = "";
    try {
      await api("/admin/lojas/" + loja.id + "/" + acao, "POST", motivo);
    } catch (erro) {
      erroItem.textContent = erro.message;
      filaAdmin.disabled = false;
      if (document.activeElement === document.body && item.contains(foco)) foco.focus();
      return;
    }
    const perdeuFoco = document.activeElement === document.body || item.contains(document.activeElement);
    item.remove();
    $("admin-resultado").textContent = loja.nome + (acao === "aprovar" ? " aprovada." : " recusada.");
    if (location.hash === "#admin") {
      if (perdeuFoco) $("admin-titulo").focus();
      await adm();
    }
    filaAdmin.disabled = false;
  }

  async function adm() {
    const lista = $("admin-lista"), msg = $("admin-msg"), consulta = ++consultaAdmin;
    msg.textContent = "Carregando…";
    try {
      const lojas = await api("/admin/lojas");
      if (consulta !== consultaAdmin) return;
      const cards = document.createDocumentFragment();
      msg.textContent = lojas.length ? "" : "Nenhuma loja em análise.";
      for (const loja of lojas) {
        const item = document.createElement("article"); item.className = "rede-item";
        item.append(texto("h2",loja.nome),texto("p",[loja.cnpj,loja.dados?.cidade,loja.dados?.uf].filter(Boolean).join(" · ")));
        const acoes = document.createElement("div"); acoes.className = "rede-acoes";
        const aprovar = texto("button","Aprovar"), recusar = texto("button","Recusar");
        aprovar.type = recusar.type = "button";
        aprovar.className = "btn"; recusar.className = "btn ghost";
        const form = document.createElement("form");
        form.className = "rede-form"; form.hidden = true;
        const label = texto("label","Motivo da recusa");
        const motivo = document.createElement("textarea");
        motivo.id = "admin-motivo-" + loja.id;
        motivo.name = "motivo"; motivo.required = true; motivo.maxLength = 300;
        motivo.autocomplete = "off"; motivo.rows = 3;
        label.htmlFor = motivo.id;
        const acoesRecusa = document.createElement("div"); acoesRecusa.className = "rede-acoes";
        const confirmar = texto("button","Confirmar recusa"), voltar = texto("button","Voltar");
        confirmar.type = "submit"; confirmar.className = "btn";
        voltar.type = "button"; voltar.className = "btn ghost";
        const erroItem = texto("p","");
        erroItem.id = "admin-status-" + loja.id;
        erroItem.setAttribute("role","status");
        motivo.setAttribute("aria-describedby",erroItem.id);
        aprovar.onclick = () => decidirLoja(loja,item,erroItem,"aprovar");
        recusar.onclick = () => {
          acoes.hidden = true; form.hidden = false;
          erroItem.textContent = "";
          motivo.focus();
        };
        voltar.onclick = () => {
          form.reset(); form.hidden = true; acoes.hidden = false;
          motivo.removeAttribute("aria-invalid");
          erroItem.textContent = "";
          recusar.focus();
        };
        form.onsubmit = event => {
          event.preventDefault();
          if (!motivo.value.trim()) {
            erroItem.textContent = "Informe o motivo da recusa.";
            motivo.setAttribute("aria-invalid","true");
            motivo.focus();
            return;
          }
          decidirLoja(loja,item,erroItem,"recusar",{motivo:motivo.value.trim()});
        };
        motivo.oninput = () => {
          if (motivo.hasAttribute("aria-invalid")) {
            motivo.removeAttribute("aria-invalid");
            erroItem.textContent = "";
          }
        };
        acoes.append(aprovar,recusar);
        acoesRecusa.append(confirmar,voltar);
        form.append(label,motivo,acoesRecusa);
        item.append(acoes,form,erroItem);
        cards.append(item);
      }
      const focoNaFila = lista.contains(document.activeElement);
      lista.replaceChildren(cards);
      if (focoNaFila) $("admin-titulo").focus();
    } catch (erro) {
      if (consulta === consultaAdmin) msg.textContent = erro.message;
    }
  }

  $("reenviar-loja").onclick = async () => {
    try { await api("/estabelecimento/reenviar", "POST"); await PetPassAuth.sincronizar(); }
    catch (erro) { $("perfil-credenciamento").textContent = erro.message; }
  };
  let perfilPreenchido = false;
  function navegar() {
    const rota = location.hash.slice(1);
    if (rota !== "perfil" || !PetPassAuth.estado.loja?.dados) {
      perfilPreenchido = false;
      salvarPerfil.disabled = true;
    }
    if (rota === "mapa") buscarMapa();
    if (rota === "loja-publica") detalhe();
    if (rota === "cadastro") requestAnimationFrame(cadastro.prepararMapa);
    if (rota === "admin" && PetPassAuth.estado.usuario?.papel === "ADMIN" && !filaAdmin.disabled) adm();
    if (rota === "perfil" && PetPassAuth.estado.usuario?.papel === "LOJISTA") {
      const loja = PetPassAuth.estado.loja;
      $("perfil-credenciamento").textContent = loja?.credenciamento === "RECUSADA" ? "Cadastro recusado. " + loja.motivo
        : loja?.credenciamento === "APROVADA" ? "Loja aprovada." : "Cadastro em análise.";
      $("reenviar-loja").hidden = loja?.credenciamento !== "RECUSADA";
      if (loja?.dados && !perfilPreenchido) {
        perfil.preencher(loja.dados);
        perfilPreenchido = true;
        salvarPerfil.disabled = false;
      }
      requestAnimationFrame(perfil.prepararMapa);
    }
  }

  window.PetPassRede = {estado,api,localidade,lerDados:() => cadastro.ler(),texto};
  window.addEventListener("hashchange",() => {
    navegar();
    if (PetPassAuth.estado.usuario?.papel === "LOJISTA" && ["#inicio","#perfil"].includes(location.hash)) {
      PetPassAuth.sincronizar().catch(() => {});
    }
  });
  window.addEventListener("petpass:sessao",() => {
    if (!["#mapa", "#loja-publica"].includes(location.hash)) navegar();
  });
  $("estado-voltar").href = "#mapa";
  if (!location.hash) location.hash = "mapa";
  navegar();
})();
