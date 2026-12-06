package com.petpass.api.application.assinaturas;

import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.enums.StatusAssinatura;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.AssinaturaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
public class Pagamentos {
    private final JdbcClient db;
    private final AssinaturaRepository assinaturas;
    private final GatewayPagamento gateway;
    private final Clock clock;

    public record Cobranca(UUID id, BigDecimal valor, String status, LocalDate vencimento,
                           String pix, boolean permiteSimular) {}

    private LocalDate hoje() { return LocalDate.ofInstant(clock.instant(), Periodos.FUSO); }

    void emitir(Assinatura a, LocalDate referencia) {
        if (a.getUnidadeAdesaoId() != null) return;
        db.sql("""
            INSERT INTO pagamentos(assinatura_id,valor,referencia,vencimento)
            VALUES (:id,:valor,:dia,:vence) ON CONFLICT (assinatura_id,referencia) DO NOTHING
            """).param("id",a.getId()).param("valor",a.getPrecoAplicado()).param("dia",referencia)
            .param("vence",referencia.plusDays(3)).update();
    }

    private Assinatura aberta(UUID tutor) {
        return assinaturas.findWithLockByUsuarioIdAndStatusNot(tutor, StatusAssinatura.CANCELADA)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.SUBSCRIPTION_REQUIRED,"Assinatura encerrada ou ausente"));
    }

    private LocalDate aniversario(Assinatura a, LocalDate ciclo) {
        var mes = YearMonth.from(ciclo).plusMonths(1);
        return mes.atDay(Math.min(mes.lengthOfMonth(), a.getInicio().getDayOfMonth()));
    }

    // O chamador já bloqueou a assinatura. Recupera ciclos mesmo após indisponibilidade.
    public void atualizar(Assinatura a) {
        if (a.getUnidadeAdesaoId() != null) return;
        LocalDate dia = hoje();
        LocalDate ciclo = a.getProximaRenovacao();
        while (ciclo != null && !ciclo.isAfter(dia)) {
            emitir(a,ciclo);
            ciclo = aniversario(a,ciclo);
            a.setProximaRenovacao(ciclo);
        }
        db.sql("UPDATE pagamentos SET status='VENCIDA' WHERE assinatura_id=:id AND status='PENDENTE' AND vencimento<=:dia")
            .param("id",a.getId()).param("dia",dia).update();
        if (a.getStatus() != StatusAssinatura.AGUARDANDO_PAGAMENTO) {
            boolean vencida = db.sql("SELECT EXISTS(SELECT 1 FROM pagamentos WHERE assinatura_id=:id AND status='VENCIDA')")
                .param("id",a.getId()).query(Boolean.class).single();
            a.setStatus(vencida ? StatusAssinatura.INADIMPLENTE : StatusAssinatura.ATIVA);
        }
    }

    @Transactional
    public List<Cobranca> listar(UUID tutor) {
        var a = aberta(tutor);
        if (a.getUnidadeAdesaoId() != null) return List.of();
        atualizar(a);
        return db.sql("SELECT * FROM pagamentos WHERE assinatura_id=:id ORDER BY referencia DESC")
            .param("id",a.getId()).query((rs,n) -> new Cobranca(rs.getObject("id",UUID.class),
                rs.getBigDecimal("valor"),rs.getString("status"),rs.getObject("vencimento",LocalDate.class),
                gateway.codigoPix(rs.getObject("id_externo",UUID.class)),gateway.permiteSimular())).list();
    }

    @Transactional
    public void simular(UUID tutor, UUID id) {
        if (!gateway.permiteSimular()) throw new ApiException(HttpStatus.FORBIDDEN,CodigoErro.PAYMENT_DISABLED,"Simulação desligada");
        var a = aberta(tutor);
        if (a.getUnidadeAdesaoId() != null) throw cobrancaAusente();
        boolean pertence = db.sql("SELECT EXISTS(SELECT 1 FROM pagamentos WHERE id=:id AND assinatura_id=:a)")
            .param("id",id).param("a",a.getId()).query(Boolean.class).single();
        if (!pertence) throw cobrancaAusente();
        int mudou = db.sql("UPDATE pagamentos SET status='PAGA',pago_em=:hora WHERE id=:id AND status<>'PAGA'")
            .param("hora",OffsetDateTime.ofInstant(clock.instant(),ZoneOffset.UTC)).param("id",id).update();
        if (mudou > 0 && a.getStatus() == StatusAssinatura.AGUARDANDO_PAGAMENTO) {
            a.setStatus(StatusAssinatura.ATIVA);
            a.setInicio(hoje());
            a.setProximaRenovacao(aniversario(a,hoje()));
        }
        atualizar(a);
    }

    @Scheduled(cron="0 0 0 * * *",zone="America/Sao_Paulo")
    @Transactional
    public void renovar() {
        var tutores = db.sql("""
                SELECT usuario_id FROM assinaturas
                WHERE status<>'CANCELADA' AND unidade_adesao_id IS NULL ORDER BY usuario_id
                """)
            .query(UUID.class).list();
        for (UUID tutor : tutores)
            assinaturas.findWithLockByUsuarioIdAndStatusNot(tutor,StatusAssinatura.CANCELADA).ifPresent(this::atualizar);
    }

    private static ApiException cobrancaAusente() {
        return new ApiException(HttpStatus.NOT_FOUND, CodigoErro.PAYMENT_NOT_FOUND, "Cobrança não encontrada");
    }
}
