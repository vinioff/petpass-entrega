package com.petpass.api.config;

import com.petpass.api.domain.util.TentativasLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;

@Configuration
public class InfraConfig {

    /** Relógio único da aplicação (UTC). Os testes podem trocar por um relógio fixo. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Resgate de código: no máximo 10 tentativas por minuto por tutor (contra adivinhação de códigos de 5 dígitos). */
    @Bean
    public TentativasLimiter resgateLimiter(Clock clock) {
        return new TentativasLimiter(10, Duration.ofMinutes(1), clock);
    }
}
