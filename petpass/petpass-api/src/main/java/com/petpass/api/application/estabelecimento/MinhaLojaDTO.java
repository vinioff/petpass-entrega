package com.petpass.api.application.estabelecimento;

import java.util.UUID;

/** A loja do próprio lojista (inclui CNPJ e situação do credenciamento, que não saem nas listas públicas). */
public record MinhaLojaDTO(UUID id, String nome, String categoria, String cnpj, String endereco,
                           String telefone, boolean ativo, String logoUrl, String capaUrl, String credenciamento,
                           String motivo, UUID decisaoPor, java.time.Instant decisaoEm, DadosLoja dados) {
}
