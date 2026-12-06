package com.petpass.api.application.checkins;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GerarCheckinRequest(@NotBlank @Size(max = 30) String servico) {
}
