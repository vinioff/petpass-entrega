package com.petpass.tutor;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

final class ArquivoFotoPet {
    @FunctionalInterface
    interface Escrita {
        void gravar(OutputStream saida) throws IOException;
    }

    private final Path caminho;

    ArquivoFotoPet(Path raiz, String uid, String petId) {
        caminho = raiz.resolve("fotos-pets").resolve(chave(uid)).resolve(chave(petId) + ".jpg");
    }

    Path caminho() {
        return caminho;
    }

    void salvar(Escrita escrita) throws IOException {
        Path pasta = Files.createDirectories(caminho.getParent());
        Path temporario = Files.createTempFile(pasta, "foto-", ".tmp");
        try {
            try (FileOutputStream saida = new FileOutputStream(temporario.toFile())) {
                escrita.gravar(saida);
                saida.getFD().sync();
            }
            Files.move(temporario, caminho, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    void remover() throws IOException {
        Files.deleteIfExists(caminho);
    }

    private static String chave(String id) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(id.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException erro) {
            throw new IllegalStateException(erro);
        }
    }
}
