package com.petpass.api.application.usuarios;

import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;

import java.util.UUID;

public record UsuarioDTO(UUID id, String nome, String email, Papel papel, StatusUsuario status, String termosAceitos, String termosVigentes) {
}
