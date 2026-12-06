package com.petpass.api.application.checkins;

import jakarta.validation.constraints.Size;

/** Envie "codigo" (5 dígitos digitados) ou "token" (lido do QR). */
public record ResgatarRequest(@Size(max = 20) String codigo, @Size(max = 64) String token) {
}
