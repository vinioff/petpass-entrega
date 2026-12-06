package com.petpass.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
@EnableJpaAuditing
public class PetpassApiApplication {

	public static void main(String[] args) {
		for (String[] par : new String[][] {
            {"DB_PASSWORD_FILE", "spring.datasource.password"},
            {"DB_MIGRATION_PASSWORD_FILE", "spring.flyway.password"}}) {
            String arquivo = System.getenv(par[0]);
            if (arquivo != null && !arquivo.isBlank()) {
                try {
                    System.setProperty(par[1], java.nio.file.Files.readString(java.nio.file.Path.of(arquivo)).stripTrailing());
                } catch (java.io.IOException e) {
                    throw new IllegalStateException("Arquivo de segredo indisponível: " + par[0]);
                }
            }
        }
        SpringApplication.run(PetpassApiApplication.class, args);
	}

}
