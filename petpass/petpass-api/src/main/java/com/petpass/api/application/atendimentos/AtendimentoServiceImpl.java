package com.petpass.api.application.atendimentos;

import com.petpass.api.application.comum.Pagina;
import com.petpass.api.domain.entity.Consumo;
import com.petpass.api.domain.enums.StatusConsumo;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.projection.AtendimentoLinha;
import com.petpass.api.domain.projection.ConsumoTutorLinha;
import com.petpass.api.domain.service.AtendimentoService;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.ConsumoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AtendimentoServiceImpl implements AtendimentoService {

    private static final Instant SEM_LIMITE = Instant.parse("2999-12-31T00:00:00Z");
    private static final int TAMANHO_MAXIMO = 50;

    private final ConsumoRepository consumos;
    private final Clock clock;

    @Override
    public Pagina<AtendimentoLinha> listar(UUID estabelecimentoId, LocalDate de, LocalDate ate, String servico,
                                           int page, int size) {
        if (de != null && ate != null && de.isAfter(ate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CodigoErro.INVALID_REQUEST,
                    "A data inicial é depois da data final");
        }
        Instant inicio = de == null ? Instant.EPOCH : Periodos.inicioDoDia(de);
        Instant fim = ate == null ? SEM_LIMITE : Periodos.inicioDoDia(ate.plusDays(1)); // "ate" é inclusivo
        String filtro = servico == null ? "" : servico.trim().toUpperCase();

        Page<AtendimentoLinha> resultado = consumos.listarDaLoja(
                estabelecimentoId, inicio, fim, filtro, pagina(page, size));
        return Pagina.de(resultado.getContent(), resultado.getNumber(), resultado.getSize(),
                resultado.getTotalElements());
    }

    @Override
    @Transactional
    public Consumo cancelar(UUID estabelecimentoId, UUID consumoId, UUID canceladoPor, String motivo) {
        String texto = motivo == null ? "" : motivo.trim();
        if (texto.isEmpty() || texto.length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CodigoErro.INVALID_REQUEST,
                    "Informe o motivo do cancelamento (até 200 caracteres)");
        }
        // Linha travada: dois cancelamentos simultâneos não devolvem a cota duas vezes.
        Consumo consumo = consumos.findWithLockByIdAndEstabelecimentoId(consumoId, estabelecimentoId)
                .orElseThrow(AtendimentoNaoEncontrado::atendimento);
        if (consumo.getStatus() == StatusConsumo.CANCELADO) {
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.ATTENDANCE_ALREADY_CANCELLED,
                    "Este atendimento já foi cancelado");
        }
        // A cota volta sozinha: ela só conta atendimentos VALIDADOS.
        consumo.setStatus(StatusConsumo.CANCELADO);
        consumo.setCanceladoEm(clock.instant());
        consumo.setCanceladoPor(canceladoPor);
        consumo.setCanceladoMotivo(texto);
        return consumo;
    }

    @Override
    public Pagina<ConsumoTutorLinha> historico(UUID tutorId, YearMonth mes, int page, int size) {
        LocalDate referencia = mes == null
                ? Periodos.mesReferencia(clock.instant())
                : mes.atDay(1);
        Page<ConsumoTutorLinha> resultado = consumos.historicoDoTutor(
                tutorId, Periodos.inicioDoMes(referencia), Periodos.inicioDoProximoMes(referencia),
                pagina(page, size));
        return Pagina.de(resultado.getContent(), resultado.getNumber(), resultado.getSize(),
                resultado.getTotalElements());
    }

    private static PageRequest pagina(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), TAMANHO_MAXIMO));
    }
}
