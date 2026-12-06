package com.petpass.api.domain.projection;

import com.petpass.api.domain.enums.StatusConsumo;

import java.time.Instant;
import java.util.UUID;

public record Resgate(UUID consumoId, String lojaNome, String servicoCodigo, String servicoNome,
                      StatusConsumo status, int cotaTotal, long cotaRestante, Instant data) {
}
