package com.petpass.api.domain.projection;

import com.petpass.api.domain.entity.CheckinSessao;

/** Sessão recém-criada com o token em claro (só existe nesta resposta). */
public record SessaoGerada(CheckinSessao sessao, String token) {
}
