package com.petpass.api.application.estabelecimento;

import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.service.EstabelecimentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Loja do lojista logado. O id da loja nunca vem do cliente: sai do usuário autenticado. */
@Component
@RequiredArgsConstructor
public class LojaAtual {

    private final UsuarioAtual usuarios;
    private final EstabelecimentoService lojas;

    public Estabelecimento exigir(Jwt jwt) {
        var lojista = usuarios.exigirLojista(jwt);
        Estabelecimento loja = lojas.buscarPorProprietario(lojista.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.MERCHANT_NOT_FOUND,
                        "Loja ainda não cadastrada"));
        if (lojista.getStatus() != StatusUsuario.ATIVO || !Boolean.TRUE.equals(loja.getAtivo())) {
            throw new ApiException(HttpStatus.FORBIDDEN, CodigoErro.MERCHANT_NOT_ACTIVE,
                    "O credenciamento do lojista e da loja precisa estar ativo");
        }
        return loja;
    }
}
