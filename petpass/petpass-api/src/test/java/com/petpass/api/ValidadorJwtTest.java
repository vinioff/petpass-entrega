package com.petpass.api;

import com.petpass.api.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ValidadorJwtTest {
    @Test
    @SuppressWarnings("unchecked")
    void exigeProjetoExpiracaoEmissorEAudiencia() throws Exception {
        var config = new SecurityConfig();
        assertThrows(IllegalArgumentException.class, () -> config.jwtDecoder(""));
        var field = NimbusJwtDecoder.class.getDeclaredField("jwtValidator");
        field.setAccessible(true);
        var validator = (OAuth2TokenValidator<Jwt>) field.get(config.jwtDecoder("petpass-audit"));
        var agora = Instant.now();
        assertFalse(validator.validate(token("petpass-audit", "petpass-audit", agora.plusSeconds(90))).hasErrors());
        assertTrue(validator.validate(token("petpass-audit", "petpass-audit", null)).hasErrors());
        assertTrue(validator.validate(token("petpass-audit", "petpass-audit", agora.minusSeconds(300))).hasErrors());
        assertTrue(validator.validate(token("outro-projeto", "petpass-audit", agora.plusSeconds(90))).hasErrors());
        assertTrue(validator.validate(token("petpass-audit", "outro-projeto", agora.plusSeconds(90))).hasErrors());
    }

    private Jwt token(String emissor, String audiencia, Instant exp) {
        var jwt = Jwt.withTokenValue("fixture").header("alg","RS256").subject("tutor")
                .issuer("https://securetoken.google.com/" + emissor).audience(List.of(audiencia));
        if (exp != null) jwt.expiresAt(exp);
        return jwt.build();
    }
}
