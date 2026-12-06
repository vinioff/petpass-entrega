package com.petpass.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import java.util.Objects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * Login com Firebase Auth: o app e o portal entram pelo Firebase e mandam o ID token (um JWT) no cabeçalho
 * Authorization. A API só confere o token; senhas nunca passam por aqui. O papel (tutor ou lojista) fica no
 * Postgres e nunca vem do token.
 */
@Configuration
public class SecurityConfig {

    /** Chaves públicas que assinam os ID tokens do Firebase. */
    private static final String FIREBASE_JWK_URI =
            "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, Environment env, List<JwtDecoder> decoders,
            @org.springframework.beans.factory.annotation.Qualifier("jwtDecoder") JwtDecoder firebase) throws Exception {
        boolean teste = env.acceptsProfiles(Profiles.of("(dev | test) & !prod"));
        if (!teste && (decoders.size() != 1 || !Objects.equals(decoders.getFirst(), firebase))) {
            throw new IllegalStateException("Somente o decoder Firebase é permitido fora de dev/test");
        }
        JwtDecoder decoder = decoders.stream().filter(d -> d != firebase).findFirst().orElse(firebase);
        http
                .csrf(csrf -> csrf.disable())                       // API sem cookie de sessão: o token vai no cabeçalho
                .cors(Customizer.withDefaults())                     // usa a configuração do CorsConfig
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.GET, "/v1/planos/**", "/v1/imagens/**", "/v1/mapa/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/v1/mapa/geocodificar").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())               // negar por padrão
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.decoder(decoder)));
        return http.build();
    }

    /**
     * Valida assinatura, validade, emissor (https://securetoken.google.com/{projeto}) e audiência ({projeto}).
     * Um token de outro projeto Firebase é recusado.
     */
    @Bean
    public JwtDecoder jwtDecoder(@Value("${app.firebase.project-id}") String projectId) {
        if (!projectId.matches("[a-z][a-z0-9-]{4,28}[a-z0-9]")) {
            throw new IllegalArgumentException("FIREBASE_PROJECT_ID inválido ou vazio");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(FIREBASE_JWK_URI).build();

        OAuth2TokenValidator<Jwt> emissor =
                JwtValidators.createDefaultWithIssuer("https://securetoken.google.com/" + projectId);
        OAuth2TokenValidator<Jwt> audiencia = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(projectId));

        OAuth2TokenValidator<Jwt> expiracao = new JwtClaimValidator<java.time.Instant>(
                JwtClaimNames.EXP, Objects::nonNull);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(emissor, audiencia, expiracao));
        return decoder;
    }
}
