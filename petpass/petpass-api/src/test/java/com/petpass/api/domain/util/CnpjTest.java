package com.petpass.api.domain.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CnpjTest {

    @Test
    void aceitaCnpjValidoComOuSemMascara() {
        assertTrue(Cnpj.valido("11.222.333/0001-81"));
        assertTrue(Cnpj.valido("11222333000181"));
    }

    @Test
    void recusaDigitoVerificadorErrado() {
        assertFalse(Cnpj.valido("11.222.333/0001-82"));
    }

    @Test
    void recusaTamanhoErradoSequenciaRepetidaENulo() {
        assertFalse(Cnpj.valido("1122233300018"));
        assertFalse(Cnpj.valido("00.000.000/0000-00"));
        assertFalse(Cnpj.valido("11.111.111/1111-11"));
        assertFalse(Cnpj.valido(""));
        assertFalse(Cnpj.valido(null));
    }

    @Test
    void normalizaRemovendoPontuacao() {
        assertEquals("11222333000181", Cnpj.normalizar("11.222.333/0001-81"));
    }
}
