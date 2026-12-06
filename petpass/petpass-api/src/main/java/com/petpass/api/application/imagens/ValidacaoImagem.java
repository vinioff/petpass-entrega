package com.petpass.api.application.imagens;

import com.petpass.api.domain.enums.ImageExtension;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;

@Component
public class ValidacaoImagem {
    @Value("${app.imagens.max-bytes:2097152}")
    private long maxBytes;

    public ImageExtension validar(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Arquivo vazio");
        }
        if (bytes.length > maxBytes) {
            throw new ResponseStatusException(HttpStatusCode.valueOf(413), "Arquivo grande demais");
        }
        return ImageExtension.detect(bytes)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Use PNG ou JPEG"));
    }

    /** Confere se os bytes da foto podem de fato ser decodificados. */
    public ImageExtension validarFoto(byte[] bytes) {
        ImageExtension formato = validar(bytes);
        try (var entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var leitores = ImageIO.getImageReadersByFormatName(formato.getSuffix());
            var leitor = leitores.next();
            try {
                leitor.setInput(entrada);
                if ((long) leitor.getWidth(0) * leitor.getHeight(0) > 16_000_000) {
                    throw new ResponseStatusException(HttpStatusCode.valueOf(413), "A foto deve ter até 16 megapixels");
                }
                leitor.read(0);
                return formato;
            } finally {
                leitor.dispose();
            }
        } catch (IOException | IllegalArgumentException erro) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "A foto JPEG ou PNG não pôde ser lida");
        }
    }
}
