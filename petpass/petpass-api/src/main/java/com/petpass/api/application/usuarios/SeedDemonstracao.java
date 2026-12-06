package com.petpass.api.application.usuarios;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.infra.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Component
@Profile("dev & !prod")
@RequiredArgsConstructor
public class SeedDemonstracao implements ApplicationRunner {
    private final UsuarioRepository usuarios;
    private final Environment env;

    @Override @Transactional
    public void run(ApplicationArguments args) {
        for (var papel : new Papel[]{Papel.TUTOR,Papel.LOJISTA}) {
            String prefixo = "DEMO_" + papel.name();
            String uid = env.getProperty(prefixo + "_UID","");
            String email = env.getProperty(prefixo + "_EMAIL","").trim().toLowerCase(Locale.ROOT);
            if (uid.isBlank() && email.isBlank()) continue;
            if (uid.isBlank() || !email.contains("@")) throw new IllegalStateException("Configure UID e e-mail de demonstração");
            var existente = usuarios.findByAuthUid(uid);
            if (existente.isPresent()) {
                if (existente.get().getPapel()!=papel || !existente.get().getEmail().equals(email))
                    throw new IllegalStateException("Conta de demonstração diverge do cadastro existente");
                continue;
            }
            usuarios.save(Usuario.builder().authUid(uid).email(email).nome("Demonstração "+papel.name())
                .papel(papel).status(papel==Papel.TUTOR ? StatusUsuario.ATIVO : StatusUsuario.PENDENTE).build());
        }
    }
}
