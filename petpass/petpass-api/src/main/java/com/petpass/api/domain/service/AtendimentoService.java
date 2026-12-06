package com.petpass.api.domain.service;

import com.petpass.api.application.comum.Pagina;
import com.petpass.api.domain.entity.Consumo;
import com.petpass.api.domain.projection.AtendimentoLinha;
import com.petpass.api.domain.projection.ConsumoTutorLinha;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

public interface AtendimentoService {

    Pagina<AtendimentoLinha> listar(UUID estabelecimentoId, LocalDate de, LocalDate ate, String servico,
                                    int page, int size);

    /** Cancela o atendimento com motivo e devolve a cota (uma única vez). */
    Consumo cancelar(UUID estabelecimentoId, UUID consumoId, UUID canceladoPor, String motivo);

    Pagina<ConsumoTutorLinha> historico(UUID tutorId, YearMonth mes, int page, int size);
}
