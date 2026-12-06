package com.petpass.api.application.atendimentos;

import com.petpass.api.domain.projection.ConsumoTutorLinha;

import java.time.Instant;
import java.util.UUID;

public record ConsumoTutorDTO(UUID id, Instant data, String loja, String servicoCodigo, String servico,
                              String status) {

    public static ConsumoTutorDTO de(ConsumoTutorLinha l) {
        return new ConsumoTutorDTO(l.id(), l.data(), l.lojaNome(), l.servicoCodigo(), l.servicoNome(),
                l.status().name());
    }
}
