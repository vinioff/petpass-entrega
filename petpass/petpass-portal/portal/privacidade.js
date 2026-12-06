for (const painel of document.querySelectorAll("[data-privacidade]")) {
  const msg = painel.querySelector('[role="status"]');
  painel.querySelector("[data-exportar]").onclick = async () => {
    try {
      const dados = await PetPassRede.api("/me/dados");
      const url = URL.createObjectURL(new Blob([JSON.stringify(dados,null,2)], {type:"application/json"}));
      const a = document.createElement("a"); a.href=url; a.download="meus-dados-petpass.json"; a.click();
      setTimeout(() => URL.revokeObjectURL(url), 30000); msg.textContent="Exportação pronta.";
    } catch (e) { msg.textContent=e.message; }
  };
  painel.querySelector("[data-excluir]").onclick = async () => {
    if (!confirm("Excluir sua conta, os pets e as conversas? A loja sairá do mapa. Esta ação é permanente.")) return;
    try {
      await PetPassRede.api("/me","DELETE");
      let mensagem = "Conta e dados do assistente excluídos.";
      try { await PetPassAuth.estado.fb.deleteUser(PetPassAuth.estado.auth.currentUser); }
      catch (_) { mensagem += " A exclusão do login no Firebase precisa ser concluída pela equipe."; }
      await PetPassAuth.sair(); PetPassRede.estado("Conta excluída",mensagem);
    } catch (e) { msg.textContent=e.message; }
  };
}
