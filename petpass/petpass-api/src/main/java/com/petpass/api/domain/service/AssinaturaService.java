package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.entity.Plano;
import com.petpass.api.domain.projection.Cotas;

import java.util.Optional;
import java.util.UUID;

public interface AssinaturaService {

    /** Contrata um plano (pagamento SIMULADO no MVP). 409 se o tutor já tem assinatura ativa. */
    Assinatura contratar(UUID usuarioId, String planoCodigo);

    Assinatura mudar(UUID usuarioId, String planoCodigo);

    Optional<Assinatura> atual(UUID usuarioId);

    /** Cancela a assinatura ativa. Política provisória: encerra hoje, sem reembolso (a definir pela equipe). */
    Assinatura cancelar(UUID usuarioId);

    Cotas cotas(UUID usuarioId);

    /** Regra única de cota do mês: usada pela consulta do tutor e pelo resgate. */
    Cotas cotasDe(Assinatura assinatura, Plano plano);

    Cotas cotasDe(Assinatura assinatura, Plano plano, java.time.LocalDate mes);
}
