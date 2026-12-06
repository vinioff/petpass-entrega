package com.petpass.api.application.usuarios;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.infra.repository.UsuarioRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {
    private final UsuarioRepository usuarios;

    @Value("${ADMIN_FIREBASE_UID:}")
    private String uid;
    @Value("${ADMIN_EMAIL:}")
    private String email;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (uid.isBlank() && email.isBlank()) return;
        if (uid.isBlank() || uid.length() > 128 || email.length() > 160 || !email.contains("@")) {
            throw new IllegalStateException("Configure ADMIN_FIREBASE_UID e ADMIN_EMAIL juntos");
        }
        var existente = usuarios.findByAuthUid(uid);
        if (existente.isPresent()) {
            if (existente.get().getPapel() != Papel.ADMIN) {
                throw new IllegalStateException("O UID administrativo já pertence a outra conta");
            }
            return;
        }
        usuarios.save(Usuario.builder().authUid(uid).nome("Admin Pet Pass")
                .email(email.trim().toLowerCase(Locale.ROOT)).papel(Papel.ADMIN).status(StatusUsuario.ATIVO).build());
    }
}
