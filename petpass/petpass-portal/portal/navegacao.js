
(function(){
  function qrSvg(text){
    var q=qrcode(0,'M');q.addData(text);q.make();var n=q.getModuleCount(),d='';
    for(var r=0;r<n;r++)for(var c=0;c<n;c++)if(q.isDark(r,c))d+='M'+c+' '+r+'h1v1h-1z';
    return '<svg viewBox="0 0 '+n+' '+n+'" shape-rendering="crispEdges" aria-hidden="true"><path d="'+d+'" fill="currentColor"/></svg>';
  }
  window.PPqr=function(root){(root||document).querySelectorAll('[data-qr]').forEach(function(el){el.innerHTML=qrSvg(el.getAttribute('data-qr'))})};
  window.PPqrSvg=qrSvg;
})();


(function(){
  document.querySelectorAll('[data-net]').forEach(function(root){
    var chips=root.parentNode.querySelectorAll('.chip'),els=root.querySelectorAll('[data-pid]'),cnt=root.querySelector('[data-count]');
    function pick(id){els.forEach(function(el){el.classList.toggle('on',el.dataset.pid===id&&!el.classList.contains('on'))})}
    els.forEach(function(el){
      var b=el.tagName==='BUTTON'?el:el.querySelector('button');
      b.addEventListener('click',function(){pick(el.dataset.pid)});
    });
    chips.forEach(function(c){c.addEventListener('click',function(){
      chips.forEach(function(o){o.setAttribute('aria-pressed',o===c)});
      var f=c.dataset.f,n=0;
      els.forEach(function(el){
        var me=el.classList.contains('me'),show=me||f==='Todos'||el.dataset.type===f;
        el.hidden=!show;if(!show)el.classList.remove('on');
        if(show&&!me&&el.tagName==='LI')n++;
      });
      cnt.textContent=n===0?'Nenhum parceiro desse tipo por perto':(n+(n===1?' parceiro':' parceiros')+' por perto');
    })});
  });
  document.querySelectorAll('[data-rep]').forEach(function(root){
    var sel=root.querySelector('[data-month-select]'),months=root.querySelectorAll('[data-month]');
    sel.addEventListener('change',function(){months.forEach(function(m){m.hidden=m.dataset.month!==sel.value})});
    function money(n){return n.toFixed(2).replace('.',',')}
    root.querySelector('[data-csv]').addEventListener('click',function(){
      var m=root.querySelector('[data-month]:not([hidden])'),rows=['Serviço;Vouchers;Valor por voucher (R$);Repasse estimado (R$)'],tq=0,tm=0;
      m.querySelectorAll('tbody tr').forEach(function(tr){
        var q=+tr.dataset.qty,u=+tr.dataset.unit;tq+=q;tm+=q*u;
        rows.push([tr.dataset.svc,q,money(u),money(q*u)].join(';'));
      });
      rows.push(['Total',tq,'',money(tm)].join(';'));
      var blob=new Blob(['﻿'+rows.join('\r\n')],{type:'text/csv;charset=utf-8'}),a=document.createElement('a');
      a.href=URL.createObjectURL(blob);a.download='relatorio-petpass-'+m.dataset.month+'.csv';
      document.body.appendChild(a);a.click();a.remove();setTimeout(function(){URL.revokeObjectURL(a.href)},1000);
    });
  });
})();


(function(){
  var TTL=120, tick=null, session=null, busy=false, gen=0, lastSr=null;
  var NAMES=['login','cadastro','inicio','planos','checkin','parceiros','relatorios','perfil','termos','politica-de-privacidade','minha-assinatura','planos-tutor','resgatar','historico','mapa','loja-publica','admin','estado','perfil-tutor','pets','atendimentos','solicitacoes-adesao'];
  var EMPTY='<p class="empty">Gere um check-in e o QR Code aparece aqui.</p>';
  var panel=document.querySelector('#checkin [data-panel]');
  var newBtn=document.querySelector('#checkin [data-act="new"]');
  var seletor=document.getElementById('checkin-servico');
  var valorServico=document.getElementById('checkin-servico-valor');
  var opcoes=document.getElementById('checkin-opcoes');
  var msgCatalogo=document.getElementById('checkin-catalogo-msg');
  var recarregar=document.getElementById('checkin-recarregar');
  var carregandoCatalogo=false;
  var pollT=null;
  var PLANO={SILVER:'Pet Silver',GOLD:'Pet Gold',PLATINUM:'Pet Platinum'};
  function esc(v){return String(v).replace(/[&<>"']/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]})}
  function api(){return window.PetPassApi}
  function stop(){if(tick){clearInterval(tick);tick=null}if(pollT){clearInterval(pollT);pollT=null}}
  function cancelarPendente(){
    // ao sair da tela com um QR ainda valendo, avisa a API (melhor esforço: se falhar, ele expira em 2 minutos)
    if(session&&!session.done&&session.id&&api()){api().request('/estabelecimento/check-ins/'+session.id+'/cancelar',{method:'POST'}).catch(function(){})}
  }
  function resetCheckin(){cancelarPendente();gen++;busy=false;stop();session=null;lastSr=null;newBtn.disabled=seletor.disabled;newBtn.textContent='Gerar QR Code';panel.innerHTML=EMPTY}

  function abrirServicos(aberto) {
    opcoes.hidden = !aberto;
    seletor.setAttribute('aria-expanded', String(aberto));
    if (aberto) opcoes.querySelector('input:checked')?.focus();
  }
  function fecharServicos() {
    abrirServicos(false);
    seletor.focus();
  }
  seletor.addEventListener('click', () => abrirServicos(opcoes.hidden));
  opcoes.addEventListener('change', event => {
    valorServico.textContent = event.target.labels[0].textContent;
  });
  opcoes.addEventListener('click', event => {
    if (event.target.matches('input[type="radio"]') && event.detail > 0) fecharServicos();
  });
  seletor.parentElement.addEventListener('keydown', event => {
    if (opcoes.hidden) return;
    if (event.key === 'Escape') {
      event.preventDefault();
      fecharServicos();
    } else if (event.target.matches('input[type="radio"]') && ['Enter', ' '].includes(event.key)) {
      event.preventDefault();
      event.target.click();
      fecharServicos();
    }
  });

  async function carregarServicos() {
    if (!api() || carregandoCatalogo || !seletor.disabled) return;
    var retomando = document.activeElement === recarregar;
    carregandoCatalogo = true;
    recarregar.disabled = true;
    msgCatalogo.textContent = 'Carregando serviços…';
    try {
      var planos = await api().listarPlanos();
      var catalogo = new Map(planos.flatMap(plano => plano.servicos).map(servico => [servico.codigo, servico.nome]));
      if (!catalogo.size) throw new Error('Catálogo vazio');
      var lista = document.createDocumentFragment();
      for (const padrao of [/^BANHO/, /^TOSA_/, /_PELAGEM$/, /./]) {
        for (const [codigo, nome] of catalogo) {
          if (!padrao.test(codigo)) continue;
          const linha = document.createElement('label');
          linha.className = 'opt';
          const radio = document.createElement('input');
          radio.type = 'radio';
          radio.name = 'checkin-servico';
          radio.value = codigo;
          linha.append(radio, nome);
          if (!lista.childElementCount) {
            radio.checked = true;
            valorServico.textContent = nome;
          }
          lista.append(linha);
          catalogo.delete(codigo);
        }
      }
      opcoes.append(lista);
      seletor.disabled = newBtn.disabled = false;
      msgCatalogo.textContent = '';
      recarregar.hidden = true;
      if (retomando && location.hash === '#checkin' && document.activeElement === document.body) seletor.focus();
    } catch {
      msgCatalogo.textContent = 'Não foi possível carregar os serviços. Tente de novo.';
      recarregar.hidden = false;
    } finally {
      carregandoCatalogo = recarregar.disabled = false;
    }
  }

  recarregar.addEventListener('click', carregarServicos);
  document.addEventListener('DOMContentLoaded', () => {
    if (location.hash === '#checkin') carregarServicos();
  });

  function route(){
    var h=(location.hash||'').slice(1), name=NAMES.indexOf(h)>-1?h:'login';
    document.querySelectorAll('[data-go]').forEach(function(a){a.setAttribute('aria-current',a.dataset.go===name?'page':'false')});
    var g=document.querySelector('[data-greet]');if(g){var hr=new Date().getHours();g.textContent=hr<12?'Bom dia':hr<18?'Boa tarde':'Boa noite'}
    if(name==='checkin')carregarServicos();else{abrirServicos(false);resetCheckin()}
    window.scrollTo(0,0);
  }
  window.addEventListener('hashchange',route);

  document.querySelectorAll('form[data-form]').forEach(function(f){
    var terms=f.querySelector('[data-terms]'),err=f.querySelector('[data-err]');
    terms.addEventListener('change',function(){err.hidden=terms.checked;terms.removeAttribute('aria-invalid')});
    f.addEventListener('submit',function(e){
      e.preventDefault();
      if(!terms.checked){err.hidden=false;terms.setAttribute('aria-invalid','true');terms.focus();return}
      location.hash='inicio';
    });
  });
  document.querySelectorAll('[data-forgot]').forEach(function(a){a.addEventListener('click',function(e){e.preventDefault()})});
  document.querySelectorAll('[data-eye]').forEach(function(eye){
    var pw=eye.parentNode.querySelector('input');
    eye.addEventListener('click',function(){var show=pw.type==='password';pw.type=show?'text':'password';eye.textContent=show?'Ocultar':'Mostrar';eye.setAttribute('aria-pressed',show);eye.setAttribute('aria-label',show?'Ocultar senha':'Mostrar senha')});
  });
  var cnpj=document.querySelector('[data-cnpj]');
  if(cnpj)cnpj.addEventListener('input',function(){
    var d=cnpj.value.replace(/\D/g,'').slice(0,14),o='';
    for(var i=0;i<d.length;i++){o+=d[i];if(i===1||i===4)o+='.';if(i===7)o+='/';if(i===11)o+='-'}
    cnpj.value=o;
  });
  document.getElementById('logout').addEventListener('click',resetCheckin);
  const documentos = new Set(["#termos", "#politica-de-privacidade"]);
  const linksDeOrigem = new Map();
  const marca = document.querySelector(".bar .brand");
  marca.inert = getComputedStyle(marca).pointerEvents === "none";
  let destinoPendente;

  function cliqueComum(evento) {
    return evento.button === 0 && !evento.ctrlKey && !evento.metaKey && !evento.shiftKey && !evento.altKey;
  }

  document.querySelectorAll('a[href="#termos"], a[href="#politica-de-privacidade"]').forEach(link => {
    link.addEventListener("click", evento => {
      if (!cliqueComum(evento) || link.hash === location.hash) return;
      linksDeOrigem.set(location.hash, link);
      destinoPendente = link.hash;
    });
  });
  window.addEventListener("hashchange", evento => {
    marca.inert = getComputedStyle(marca).pointerEvents === "none";
    const destino = location.hash;
    const abriuDocumento = destino === destinoPendente;
    if (abriuDocumento) {
      history.replaceState({ ...history.state, petpassVoltar: true }, "");
    }
    destinoPendente = null;
    const origem = linksDeOrigem.get(destino);
    if (!abriuDocumento && documentos.has(new URL(evento.oldURL).hash) && origem?.getClientRects().length) {
      origem.focus();
    } else if (documentos.has(destino)) {
      document.querySelector(destino + " h1").focus({ preventScroll: true });
    }
  });
  document.querySelectorAll("[data-back]").forEach(link => {
    link.addEventListener("click", evento => {
      if (!cliqueComum(evento) || !history.state?.petpassVoltar) return;
      evento.preventDefault();
      history.back();
    });
  });
  document.getElementById("pular-conteudo").addEventListener("click", evento => {
    if (!cliqueComum(evento)) return;
    evento.preventDefault();
    document.getElementById("conteudo-principal").focus();
  });

  function grp(c){return c.slice(0,2)+' '+c.slice(2)}
  function fail(title,msg,btn){
    panel.innerHTML='<div class="state" role="alert"><h2>'+esc(title)+'</h2><p class="sub">'+esc(msg)+'</p></div><button class="btn" type="button" data-act="again">'+esc(btn)+'</button>';
  }
  function falhaDaApi(status,corpo){
    var d=corpo&&corpo.detail;
    if(status===401)return['Sua sessão expirou','Entre de novo para continuar.'];
    if(status===403)return['Esta conta não pode gerar check-in',d||'Entre com a conta do lojista.'];
    return['Não deu para gerar o check-in',d||'Tente de novo em instantes.'];
  }
  function mostrarExpirado(){
    stop();if(session)session.done=true;
    panel.innerHTML='<div class="state"><h2>O QR Code expirou</h2><p class="sub">Ele vale por 2 minutos. Gere outro para continuar.</p></div><button class="btn" type="button" data-act="again">Gerar novo QR Code</button>';
    var b=panel.querySelector('[data-act="again"]');if(b)b.focus();
  }
  function mostrarResgatado(d){
    stop();session.done=true;
    var plano=d.plano?(PLANO[d.plano]||d.plano):'—';
    var resta=(d.cotaRestante===null||d.cotaRestante===undefined)?'—':String(d.cotaRestante);
    panel.innerHTML='<div class="ok" role="status"><div class="tick" aria-hidden="true">✓</div><h2>Voucher validado. Pode atender!</h2></div>'
      +'<dl class="result"><dt>Tutor</dt><dd>'+esc(d.tutor||'—')+'</dd><dt>Plano</dt><dd>'+esc(plano)+'</dd><dt>Serviço</dt><dd>'+esc(session.servicoNome)+'</dd><dt>Vouchers que restam no mês</dt><dd>'+esc(resta)+'</dd></dl>'
      +'<button class="btn ghost" type="button" data-act="again">Novo check-in</button>';
  }
  /* pergunta à API como está o check-in; cb(null) se não deu para saber */
  function consultar(my,cb){
    if(!session||!session.id||!api()){cb(null);return}
    api().request('/estabelecimento/check-ins/'+session.id)
      .then(function(r){return r.ok?r.json():null})
      .then(function(d){if(my===gen&&session&&!session.done)cb(d)})
      .catch(function(){if(my===gen&&session&&!session.done)cb(null)});
  }

  function render(){
    if(!session||session.done)return;
    var left=Math.max(0,Math.ceil((session.exp-Date.now())/1000));
    if(left===0){
      stop();
      // última olhada: o tutor pode ter lido no último segundo
      consultar(gen,function(d){if(d&&d.status==='CONSUMIDO')mostrarResgatado(d);else mostrarExpirado()});
      return;
    }
    var m=Math.floor(left/60),s=String(left%60).padStart(2,'0');
    var t=panel.querySelector('.timer i'),st=panel.querySelector('.status');
    if(t){t.style.width=(left/TTL*100)+'%';st.innerHTML='Esperando o tutor ler o QR Code · vale por mais <b>'+m+':'+s+'</b>'}
    var sr=panel.querySelector('.sr');
    if(sr&&(left===60||left===30||left===10)&&lastSr!==left){lastSr=left;sr.textContent='O QR Code expira em '+left+' segundos.'}
  }
  function fresh(){
    var escolhido=opcoes.querySelector('input:checked');
    if(busy||!escolhido)return;cancelarPendente();session=null;busy=true;stop();lastSr=null;var my=++gen;
    newBtn.disabled=true;newBtn.textContent='Gerando…';
    panel.innerHTML='<p class="status" role="status">Gerando o check-in…</p>';
    function volta(){busy=false;newBtn.disabled=false;newBtn.textContent='Gerar QR Code'}
    if(!api()){volta();fail('Não consegui falar com a API','Recarregue a página e tente de novo.','Tentar de novo');return}
    var srv=escolhido.value, servicoNome=escolhido.labels[0].textContent;
    api().request('/estabelecimento/check-ins',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({servico:srv})})
      .then(function(r){return r.json().catch(function(){return{}}).then(function(corpo){return{ok:r.ok,status:r.status,corpo:corpo}})})
      .then(function(res){
        if(my!==gen){
          if(res.ok && res.corpo.id) api().request('/estabelecimento/check-ins/'+res.corpo.id+'/cancelar',{method:'POST'}).catch(function(){});
          return;
        }
        volta();
        if(!res.ok){var f=falhaDaApi(res.status,res.corpo);fail(f[0],f[1],'Tentar de novo');return}
        var d=res.corpo,qr;
        try{qr='<div class="qr">'+PPqrSvg(d.token)+'</div>'}
        catch(e){qr='<p class="sub">QR Code indisponível. Informe o código de 5 dígitos ao tutor.</p>'}
        session={id:d.id,code:d.codigo,servicoNome:servicoNome,exp:Date.now()+d.segundosRestantes*1000,done:false};
        panel.innerHTML=qr+'<p class="code" aria-hidden="true">'+grp(session.code)+'</p><span class="sr">Código para digitar no portal ou no app: '+session.code.split('').join(' ')+'</span>'
          +'<div class="timer"><i></i></div><p class="status" aria-live="off"></p><p class="sr" aria-live="polite"></p>'
          +'<button class="btn ghost" type="button" data-act="cancel">Cancelar check-in</button>';
        render();
        tick=setInterval(render,1000);
        pollT=setInterval(function(){consultar(my,function(x){
          if(!x)return;
          if(x.status==='CONSUMIDO')mostrarResgatado(x);
          else if(x.status==='EXPIRADO')mostrarExpirado();
        })},2000);
      })
      .catch(function(){
        if(my!==gen)return;
        volta();fail('Não consegui falar com a API','Ela está no ar? Confira a conexão e tente de novo.','Tentar de novo');
      });
  }
  newBtn.addEventListener('click',fresh);
  panel.addEventListener('click',function(e){
    if(e.target.closest('[data-act="again"]')){fresh();return}
    if(e.target.closest('[data-act="cancel"]')){resetCheckin()}
  });
  route();
})();
