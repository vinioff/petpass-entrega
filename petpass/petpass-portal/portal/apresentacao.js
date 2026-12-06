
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

PPqr(document);