package com.petpass.api.application.atendimentos;

import com.petpass.api.domain.projection.AtendimentoLinha;
import com.petpass.api.domain.util.Nomes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** O lojista vê só o primeiro nome e a inicial do sobrenome do tutor. */
public record AtendimentoDTO(UUID id, Instant data, String tutor, String plano, String servicoCodigo, String servico,
                             String status, BigDecimal valorRepasse) {

    public static AtendimentoDTO de(AtendimentoLinha l) {
        return new AtendimentoDTO(l.id(), l.data(), Nomes.abreviar(l.tutorNome()), l.planoCodigo(),
                l.servicoCodigo(), l.servicoNome(), l.status().name(), l.valorRepasse());
    }
}
