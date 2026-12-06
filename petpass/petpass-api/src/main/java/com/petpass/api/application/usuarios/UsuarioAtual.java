package com.petpass.api.application.usuarios;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.service.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Descobre quem é o usuário logado a partir do token. Papel e status vêm sempre do banco. */
@Component
@RequiredArgsConstructor
public class UsuarioAtual {

    private final UsuarioService usuarios;

    public Usuario exigir(Jwt jwt) {
        var u = usuarios.buscarPorAuthUid(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Cadastro não concluído"));
        if (!Privacidade.VERSAO.equals(u.getTermosVersao()))
            throw new ApiException(HttpStatus.FORBIDDEN,CodigoErro.TERMS_REQUIRED,"Aceite os termos atualizados");
        return u;
    }

    public Usuario exigirLojista(Jwt jwt) {
        Usuario usuario = exigir(jwt);
        if (usuario.getPapel() != Papel.LOJISTA) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta conta não é de lojista");
        }
        return usuario;
    }

    public Usuario exigirAdmin(Jwt jwt) {
        var usuario = exigir(jwt);
        if (usuario.getPapel() != Papel.ADMIN || usuario.getStatus() != StatusUsuario.ATIVO) {
            throw new ApiException(HttpStatus.FORBIDDEN, CodigoErro.FORBIDDEN_ROLE, "Acesso administrativo restrito");
        }
        return usuario;
    }

    /** Tutor com conta ativa. Papel e status vêm do banco, nunca do token nem do corpo da requisição. */
    public Usuario exigirTutor(Jwt jwt) {
        Usuario usuario = exigir(jwt);
        if (usuario.getPapel() != Papel.TUTOR) {
            throw new ApiException(HttpStatus.FORBIDDEN, CodigoErro.FORBIDDEN_ROLE, "Esta conta não é de tutor");
        }
        if (usuario.getStatus() != StatusUsuario.ATIVO) {
            throw new ApiException(HttpStatus.FORBIDDEN, CodigoErro.ACCOUNT_NOT_ACTIVE, "Conta ainda não está ativa");
        }
        return usuario;
    }
}
