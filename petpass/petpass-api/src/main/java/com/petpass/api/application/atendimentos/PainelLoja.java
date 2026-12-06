package com.petpass.api.application.atendimentos;

import com.petpass.api.application.estabelecimento.LojaAtual;
import com.petpass.api.domain.util.Periodos;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/estabelecimento")
@RequiredArgsConstructor
public class PainelLoja {
    private final LojaAtual lojas;
    private final JdbcClient db;
    private final Clock clock;

    @GetMapping("/inicio")
    public Resumo inicio(@AuthenticationPrincipal Jwt jwt) {
        UUID loja = lojas.exigir(jwt).getId();
        LocalDate hoje = LocalDate.now(clock.withZone(Periodos.FUSO));
        long checkins = db.sql("SELECT count(*) FROM checkin_sessoes WHERE estabelecimento_id=:loja "
                        + "AND criado_em>=:inicio AND criado_em<:fim")
                .param("loja",loja).param("inicio",OffsetDateTime.ofInstant(Periodos.inicioDoDia(hoje), ZoneOffset.UTC))
                .param("fim",OffsetDateTime.ofInstant(Periodos.inicioDoDia(hoje.plusDays(1)), ZoneOffset.UTC))
                .query(Long.class).single();
        return db.sql("SELECT count(DISTINCT usuario_id) AS assinantes,count(*) AS vouchers "
                + "FROM consumos WHERE estabelecimento_id=:loja AND mes_referencia=:mes AND status='VALIDADO'")
                .param("loja",loja).param("mes",hoje.withDayOfMonth(1))
                .query((rs,i) -> new Resumo(checkins,rs.getLong("assinantes"),rs.getLong("vouchers"))).single();
    }

    @GetMapping("/relatorio")
    public List<Linha> relatorio(@AuthenticationPrincipal Jwt jwt, @RequestParam(required=false) @org.springframework.format.annotation.DateTimeFormat(pattern="yyyy-MM") YearMonth mes) {
        LocalDate inicio = mes == null ? Periodos.mesReferencia(clock.instant()) : mes.atDay(1);
        return db.sql("""
                SELECT s.nome AS servico, count(*) AS quantidade FROM consumos c JOIN servicos s ON s.codigo=c.servico_codigo
                WHERE c.estabelecimento_id=:loja AND c.mes_referencia=:mes AND c.status='VALIDADO'
                GROUP BY s.nome ORDER BY s.nome
                """).param("loja",lojas.exigir(jwt).getId()).param("mes",inicio).query(Linha.class).list();
    }

    public record Resumo(long checkinsHoje, long assinantesMes, long vouchersMes) {}
    public record Linha(String servico, long quantidade) {}
}
