package com.petpass.api.application.atendimentos;

import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import org.springframework.http.HttpStatus;

/** Fábrica dos "não encontrado" (404) de atendimento e check-in. Visível ao pacote de check-ins. */
public final class AtendimentoNaoEncontrado {

    private AtendimentoNaoEncontrado() {
    }

    public static ApiException atendimento() {
        return new ApiException(HttpStatus.NOT_FOUND, CodigoErro.ATTENDANCE_NOT_FOUND, "Atendimento não encontrado");
    }

    public static ApiException checkin() {
        return new ApiException(HttpStatus.NOT_FOUND, CodigoErro.CHECKIN_NOT_FOUND, "Check-in não encontrado");
    }
}
