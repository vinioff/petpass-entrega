package com.petpass.api.application.estabelecimento;

import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CriarEstabelecimentoRequest(
        @NotBlank @Size(max = 160) String nome,
        @NotBlank @Size(max = 18) String cnpj,
        @NotNull CategoriaEstabelecimento categoria,
        @Size(max = 255) String endereco,
        @Size(max = 20) String telefone,
        @jakarta.validation.Valid DadosLoja dados) {
}
