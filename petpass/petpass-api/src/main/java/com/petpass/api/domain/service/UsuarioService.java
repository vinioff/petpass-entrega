package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;

import java.util.Optional;
import java.util.UUID;

public interface UsuarioService {

    Optional<Usuario> buscarPorAuthUid(String authUid);

    Optional<Usuario> buscarPorId(UUID id);

    /** Primeiro acesso: cria o usuário. TUTOR nasce ATIVO; LOJISTA nasce PENDENTE até o credenciamento. */
    Usuario criar(String authUid, String email, String nomeDoToken, Papel papel, String nomeInformado);
}
