package com.petpass.api.application.mapa;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;


import org.springframework.web.bind.annotation.*;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;

@RestController
@RequestMapping("/v1/mapa/geocodificar")
public class Geocodificacao {
    private final java.util.concurrent.Semaphore conexao = new java.util.concurrent.Semaphore(1);
    private final String contato;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final Map<String, Ponto> cache = new LinkedHashMap<>();
    private final com.petpass.api.domain.util.TentativasLimiter segundo =
            new com.petpass.api.domain.util.TentativasLimiter(1, Duration.ofSeconds(1), java.time.Clock.systemUTC());
    private final com.petpass.api.domain.util.TentativasLimiter hora =
            new com.petpass.api.domain.util.TentativasLimiter(30, Duration.ofHours(1), java.time.Clock.systemUTC());
    private Instant ultima = Instant.EPOCH;

    public Geocodificacao(@Value("${NOMINATIM_CONTACT:}") String contato) {
        this.contato = contato;
    }

    @PostMapping
    public Ponto localizar(java.security.Principal usuario, @Valid @RequestBody Busca busca) {
        // Cadastros ainda sem login compartilham uma cota de busca.
        String chave = usuario == null ? "cadastro" : "usuario:" + usuario.getName();
        if (!segundo.permitir(chave) || !hora.permitir(chave))
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, CodigoErro.RATE_LIMITED, "Limite de buscas atingido. Aguarde ou ajuste o pino no mapa.");
        String endereco = busca.endereco().trim();
        if (contato.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, CodigoErro.TEMPORARILY_UNAVAILABLE, "Busca de endereço indisponível. Ajuste o pino manualmente.");
        }
        if (!conexao.tryAcquire()) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, CodigoErro.RATE_LIMITED, "Busca em andamento");
        try {
            return consultar(endereco);
        } finally {
            conexao.release();
        }
    }

    private Ponto consultar(String endereco) {
        Ponto conhecido = cache.get(endereco);
        if (conhecido != null) return conhecido;
        Instant agora = Instant.now();
        if (Duration.between(ultima, agora).toMillis() < 1050) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, CodigoErro.RATE_LIMITED, "Aguarde para buscar outro endereço");
        }
        ultima = agora;
        String q = URLEncoder.encode(endereco, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                "https://nominatim.openstreetmap.org/search?format=jsonv2&countrycodes=br&limit=1&q=" + q))
                .timeout(Duration.ofSeconds(7)).header("User-Agent", "PetPass-Academico/1.0 (" + contato + ")")
                .header("Accept", "application/json").build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw indisponivel();
            List<Map<String, Object>> resultados = json.readValue(response.body(), new TypeReference<>() {});
            if (resultados.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, CodigoErro.ADDRESS_NOT_FOUND, "Endereço não encontrado");
            Map<String, Object> primeiro = resultados.getFirst();
            Ponto ponto = new Ponto(Double.parseDouble(primeiro.get("lat").toString()),
                    Double.parseDouble(primeiro.get("lon").toString()));
            if (cache.size() >= 100) cache.remove(cache.keySet().iterator().next());
            cache.put(endereco, ponto);
            return ponto;
        } catch (IOException | tools.jackson.core.JacksonException e) {
            throw indisponivel();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw indisponivel();
        }
    }

    private static ApiException indisponivel() {
        return new ApiException(HttpStatus.BAD_GATEWAY, CodigoErro.TEMPORARILY_UNAVAILABLE, "Serviço de localização indisponível");
    }

    public record Busca(@NotBlank @Size(max=350) String endereco) {}
    public record Ponto(double latitude, double longitude) {}
}
