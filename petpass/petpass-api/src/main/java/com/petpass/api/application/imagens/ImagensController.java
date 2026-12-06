package com.petpass.api.application.imagens;

import com.petpass.api.domain.service.ImagemService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

/** Entrega as imagens (logo e capa das lojas). Público: a imagem aparece no app e no portal por <img src>. */
@RestController
@RequestMapping("/v1/imagens")
@RequiredArgsConstructor
public class ImagensController {

    private final ImagemService service;

    // GET /v1/imagens/{id}
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> getById(@PathVariable("id") UUID id) {
        return service.buscar(id)
                .map(img -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(img.getContentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(img.getConteudo()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
