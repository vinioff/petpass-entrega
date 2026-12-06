package com.petpass.api.domain.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Períodos de cota e de relatório. A política atual é o MÊS CALENDÁRIO em America/Sao_Paulo.
 * Se a equipe decidir por ciclo a partir da assinatura, a mudança fica concentrada aqui.
 */
public final class Periodos {

    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private Periodos() {
    }

    /** Primeiro dia do mês, no fuso de São Paulo, do instante informado. */
    public static LocalDate mesReferencia(Instant instante) {
        return instante.atZone(FUSO).toLocalDate().withDayOfMonth(1);
    }

    public static Instant inicioDoMes(LocalDate mesReferencia) {
        return mesReferencia.withDayOfMonth(1).atStartOfDay(FUSO).toInstant();
    }

    public static Instant inicioDoProximoMes(LocalDate mesReferencia) {
        return mesReferencia.withDayOfMonth(1).plusMonths(1).atStartOfDay(FUSO).toInstant();
    }

    public static Instant inicioDoDia(LocalDate dia) {
        return dia.atStartOfDay(FUSO).toInstant();
    }
}
