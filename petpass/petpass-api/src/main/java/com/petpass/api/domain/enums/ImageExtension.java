package com.petpass.api.domain.enums;

import lombok.Getter;
import org.springframework.http.MediaType;

import java.util.Optional;

/**
 * Formatos aceitos para foto de perfil. Reaproveitado da aula, com duas mudanças:
 * GIF removido (foto de perfil) e detecção pelos bytes do arquivo, já que o
 * Content-Type enviado pelo cliente pode ser falsificado.
 */
public enum ImageExtension {
    PNG(MediaType.IMAGE_PNG, "png"),
    JPG(MediaType.IMAGE_JPEG, "jpg");

    @Getter
    private final MediaType mediaType;
    @Getter
    private final String suffix;

    ImageExtension(MediaType mediaType, String suffix) {
        this.mediaType = mediaType;
        this.suffix = suffix;
    }

    /** Identifica o formato pelos "magic numbers" do início do arquivo. */
    public static Optional<ImageExtension> detect(byte[] bytes) {
        if (bytes == null) {
            return Optional.empty();
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return Optional.of(PNG);
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return Optional.of(JPG);
        }
        return Optional.empty();
    }
}
