package com.petpass.api.application.checkins;

import com.petpass.api.domain.entity.CheckinSessao;
import com.petpass.api.domain.enums.StatusCheckin;
import com.petpass.api.domain.projection.CheckinDetalhe;
import com.petpass.api.domain.projection.SessaoGerada;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** "token" e "codigo" só vêm na criação (o QR é desenhado com o token). Os dados do tutor só após o resgate. */
public record CheckinDTO(UUID id, String servico, String status, String codigo, String token, Instant expiraEm,
                         long segundosRestantes, String tutor, String plano, Long cotaRestante) {

    public static CheckinDTO nova(SessaoGerada g, Instant agora) {
        CheckinSessao s = g.sessao();
        return new CheckinDTO(s.getId(), s.getServicoCodigo(), s.getStatus().name(), s.getCodigo(), g.token(),
                s.getExpiraEm(), segundos(s.getExpiraEm(), agora), null, null, null);
    }

    public static CheckinDTO de(CheckinDetalhe d, Instant agora) {
        CheckinSessao s = d.sessao();
        long restante = d.statusEfetivo() == StatusCheckin.PENDENTE ? segundos(s.getExpiraEm(), agora) : 0;
        return new CheckinDTO(s.getId(), s.getServicoCodigo(), d.statusEfetivo().name(), null, null, s.getExpiraEm(),
                restante, d.tutor(), d.planoCodigo(), d.cotaRestante());
    }

    public static CheckinDTO cancelada(CheckinSessao s) {
        return new CheckinDTO(s.getId(), s.getServicoCodigo(), s.getStatus().name(), null, null, s.getExpiraEm(),
                0, null, null, null);
    }

    private static long segundos(Instant expiraEm, Instant agora) {
        return Math.max(0, Duration.between(agora, expiraEm).getSeconds());
    }
}
