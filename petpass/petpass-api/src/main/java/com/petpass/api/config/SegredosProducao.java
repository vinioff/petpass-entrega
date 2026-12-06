package com.petpass.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import java.util.Locale;
import java.util.Set;

@Configuration
@Profile("prod")
public class SegredosProducao {
    public SegredosProducao(Environment env) {
        for (String nome : new String[]{"spring.datasource.password","spring.flyway.password"}) {
            String valor = env.getProperty(nome,"").strip().toLowerCase(Locale.ROOT);
            if (valor.length() < 12 || Set.of("changeme","postgres","password").contains(valor)
                    || valor.startsWith("changeme") || valor.startsWith("change_me") || valor.startsWith("troque") || valor.startsWith("exemplo"))
                throw new IllegalStateException("Configure uma senha própria de ao menos 12 caracteres para " + nome);
        }
    }
}
