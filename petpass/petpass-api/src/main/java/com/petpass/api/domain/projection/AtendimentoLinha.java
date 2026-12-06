package com.petpass.api.domain.projection;

import com.petpass.api.domain.enums.StatusConsumo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Linha da lista de atendimentos do lojista (nome completo do tutor; a API abrevia antes de responder). */
public record AtendimentoLinha(UUID id, Instant data, String tutorNome, String planoCodigo, String servicoCodigo,
                               String servicoNome, StatusConsumo status, BigDecimal valorRepasse) {
}
