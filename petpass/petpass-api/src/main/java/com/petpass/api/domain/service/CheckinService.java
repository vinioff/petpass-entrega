package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.CheckinSessao;
import com.petpass.api.domain.projection.CheckinDetalhe;
import com.petpass.api.domain.projection.Resgate;
import com.petpass.api.domain.projection.SessaoGerada;

import java.util.UUID;

public interface CheckinService {

    /** Lojista gera QR + código de 5 dígitos (vale 2 minutos, pelo relógio do servidor). */
    SessaoGerada gerar(UUID estabelecimentoId, String servicoCodigo);

    CheckinDetalhe detalhar(UUID estabelecimentoId, UUID checkinId);

    CheckinSessao cancelar(UUID estabelecimentoId, UUID checkinId);

    /** Tutor resgata por código digitado ou token do QR. Transacional: voucher, atendimento e cota juntos. */
    Resgate resgatar(UUID tutorId, String codigoOuToken);
}
