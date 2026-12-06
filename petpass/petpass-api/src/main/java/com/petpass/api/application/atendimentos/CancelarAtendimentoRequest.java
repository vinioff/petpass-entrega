package com.petpass.api.application.atendimentos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelarAtendimentoRequest(@NotBlank @Size(max = 200) String motivo) {
}
