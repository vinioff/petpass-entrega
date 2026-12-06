package com.petpass.api.application.atendimentos;

import com.petpass.api.domain.entity.Consumo;

import java.time.Instant;
import java.util.UUID;

public record CancelamentoDTO(UUID id, String status, Instant canceladoEm, String motivo) {

    public static CancelamentoDTO de(Consumo c) {
        return new CancelamentoDTO(c.getId(), c.getStatus().name(), c.getCanceladoEm(), c.getCanceladoMotivo());
    }
}
