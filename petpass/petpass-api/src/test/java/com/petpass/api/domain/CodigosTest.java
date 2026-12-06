package com.petpass.api.domain;

import com.petpass.api.domain.util.Codigos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CodigosTest {

    @Test
    void tokenTem43CaracteresUrlSafeEEUnico() {
        String a = Codigos.novoToken();
        assertEquals(43, a.length());
        assertTrue(Codigos.tokenValido(a));
        assertNotEquals(a, Codigos.novoToken());
    }

    @Test
    void codigoTemSempre5Digitos() {
        for (int i = 0; i < 2000; i++) {
            assertTrue(Codigos.codigoValido(Codigos.novoCodigo()));
        }
    }

    @Test
    void hashEhSha256EstavelEDiferenteDoOriginal() {
        String h = Codigos.hash("abc");
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", h);
        assertEquals(h, Codigos.hash("abc"));
    }

    @Test
    void soDigitosAceitaEspacosDoCodigoFormatado() {
        assertEquals("48205", Codigos.soDigitos("48 205"));
        assertEquals("", Codigos.soDigitos(null));
        assertFalse(Codigos.codigoValido("4820"));
        assertFalse(Codigos.tokenValido("curto"));
    }
}
