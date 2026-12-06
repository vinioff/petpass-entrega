package com.petpass.api.domain;

import com.petpass.api.domain.util.Nomes;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.domain.util.TentativasLimiter;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class PeriodosNomesLimiterTest {

    @Test
    void mesDeReferenciaUsaOFusoDeSaoPaulo() {
        // 01/12 02:30 UTC ainda é 30/11 23:30 em São Paulo: continua em novembro
        assertEquals(LocalDate.of(2026, 11, 1), Periodos.mesReferencia(Instant.parse("2026-12-01T02:30:00Z")));
        // 01/12 03:00 UTC já é 00:00 de 01/12 em São Paulo
        assertEquals(LocalDate.of(2026, 12, 1), Periodos.mesReferencia(Instant.parse("2026-12-01T03:00:00Z")));
        assertEquals(Instant.parse("2026-12-01T03:00:00Z"), Periodos.inicioDoProximoMes(LocalDate.of(2026, 11, 1)));
    }

    @Test
    void nomeDoTutorFicaAbreviadoParaOLojista() {
        assertEquals("Mariana S.", Nomes.abreviar("Mariana Souza"));
        assertEquals("Carlos P.", Nomes.abreviar("  Carlos  de Paula "));
        assertEquals("Ana", Nomes.abreviar("Ana"));
        assertEquals("", Nomes.abreviar(null));
    }

    @Test
    void limiterBloqueiaDepoisDoMaximoELiberaAposAJanela() {
        MutableClock relogio = new MutableClock();
        TentativasLimiter limiter = new TentativasLimiter(3, Duration.ofMinutes(1), relogio);
        assertTrue(limiter.permitir("a"));
        assertTrue(limiter.permitir("a"));
        assertTrue(limiter.permitir("a"));
        assertFalse(limiter.permitir("a"));
        assertTrue(limiter.permitir("b"));          // outra chave não é afetada
        relogio.avancar(Duration.ofSeconds(61));
        assertTrue(limiter.permitir("a"));          // a janela passou
    }

    /** Relógio de teste que anda só quando mandamos. */
    private static final class MutableClock extends Clock {
        private Instant agora = Instant.parse("2026-11-26T12:00:00Z");

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
