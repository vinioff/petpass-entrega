package com.petpass.api.application.assinaturas;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContratarRequest(@NotBlank @Size(max = 20) String planoCodigo) {
}
