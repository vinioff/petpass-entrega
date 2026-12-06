package com.petpass.api.application.usuarios;

import com.petpass.api.domain.enums.Papel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Primeiro acesso: o cliente informa o tipo de conta que quer. Quem decide o status é a API. */
public record CriarUsuarioRequest(
        @NotNull Papel papel,
        @Size(max = 120) String nome,
        @NotNull @AssertTrue(message = "É preciso aceitar os termos e a política de privacidade") Boolean aceiteLgpd,
        @jakarta.validation.constraints.NotBlank String termosVersao) {
    @AssertTrue(message = "Escolha tutor ou lojista")
    public boolean isPapelPublico() { return papel != Papel.ADMIN; }
}
