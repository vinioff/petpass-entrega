package com.petpass.api.application.checkins;

import com.petpass.api.domain.projection.Resgate;

import java.time.Instant;
import java.util.UUID;

public record ResgateDTO(UUID id, String loja, String servicoCodigo, String servico, String status, int cotaTotal,
                         long cotaRestante, Instant data) {

    public static ResgateDTO de(Resgate r) {
        return new ResgateDTO(r.consumoId(), r.lojaNome(), r.servicoCodigo(), r.servicoNome(), r.status().name(),
                r.cotaTotal(), r.cotaRestante(), r.data());
    }
}
