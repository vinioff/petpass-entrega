package com.petpass.tutor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ArquivoFotoPetTest {
    @Rule public final TemporaryFolder pasta = new TemporaryFolder();

    @Test
    public void trocaComEscritaIncompletaPreservaFotoAoReabrir() throws IOException {
        Path raiz = pasta.getRoot().toPath();
        ArquivoFotoPet arquivo = new ArquivoFotoPet(raiz, "tutor", "pet");
        byte[] fotoOriginal = {1, 2, 3};
        arquivo.salvar(saida -> saida.write(fotoOriginal));

        IOException falha = assertThrows(IOException.class, () -> arquivo.salvar(saida -> {
            saida.write(4);
            throw new IOException("Escrita interrompida");
        }));

        assertEquals("Escrita interrompida", falha.getMessage());
        ArquivoFotoPet reaberto = new ArquivoFotoPet(raiz, "tutor", "pet");
        assertArrayEquals(fotoOriginal, Files.readAllBytes(reaberto.caminho()));
    }
}
