package com.petpass.api.domain.projection;

import com.petpass.api.domain.enums.StatusConsumo;

import java.time.Instant;
import java.util.UUID;

public record ConsumoTutorLinha(UUID id, Instant data, String lojaNome, String servicoCodigo, String servicoNome,
                                StatusConsumo status) {
}
