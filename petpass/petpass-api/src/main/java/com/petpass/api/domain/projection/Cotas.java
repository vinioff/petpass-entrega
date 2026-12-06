package com.petpass.api.domain.projection;

import java.time.LocalDate;
import java.util.List;

/** Cota do mês da assinatura ativa. "usadas" conta só atendimentos VALIDADOS (cancelado devolve a cota). */
public record Cotas(String planoCodigo, LocalDate mesReferencia, int total, long usadas, long restantes,
                    List<String> servicosIncluidos) {
}
