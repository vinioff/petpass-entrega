package com.petpass.api.domain.projection;

import com.petpass.api.domain.entity.CheckinSessao;
import com.petpass.api.domain.enums.StatusCheckin;

/** Estado de uma sessão para o lojista. Os dados do tutor só vêm depois do resgate. */
public record CheckinDetalhe(CheckinSessao sessao, StatusCheckin statusEfetivo, String tutor, String planoCodigo,
                             Long cotaRestante) {
}
