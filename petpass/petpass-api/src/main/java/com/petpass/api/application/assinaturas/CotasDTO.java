package com.petpass.api.application.assinaturas;

import com.petpass.api.domain.projection.Cotas;

import java.util.List;

public record CotasDTO(String planoCodigo, String mesReferencia, int total, long usadas, long restantes,
                       List<String> servicosIncluidos) {

    public static CotasDTO de(Cotas c) {
        return new CotasDTO(c.planoCodigo(), c.mesReferencia().toString(), c.total(), c.usadas(), c.restantes(),
                c.servicosIncluidos());
    }
}
