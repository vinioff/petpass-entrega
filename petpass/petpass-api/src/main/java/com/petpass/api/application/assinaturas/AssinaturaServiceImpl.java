package com.petpass.api.application.assinaturas;

import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.entity.Plano;
import com.petpass.api.domain.entity.Servico;
import com.petpass.api.domain.enums.StatusAssinatura;
import com.petpass.api.domain.enums.StatusConsumo;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.projection.Cotas;
import com.petpass.api.domain.service.AssinaturaService;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.AssinaturaRepository;
import com.petpass.api.infra.repository.ConsumoRepository;
import com.petpass.api.infra.repository.PlanoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AssinaturaServiceImpl implements AssinaturaService {

    private final AssinaturaRepository assinaturas;
    private final PlanoRepository planos;
    private final ConsumoRepository consumos;
    private final Clock clock;
    private final Pagamentos pagamentos;

    @Override
    @Transactional
    public Assinatura contratar(UUID usuarioId, String planoCodigo) {
        Plano plano = buscarPlano(planoCodigo);

        if (assinaturas.findByUsuarioIdAndStatusNot(usuarioId, StatusAssinatura.CANCELADA).isPresent()) {
            throw jaAtiva();
        }

        // Preço e cota ficam gravados na assinatura: mudar o plano depois não altera contratos antigos.
        Assinatura nova = Assinatura.builder()
                .usuarioId(usuarioId)
                .planoCodigo(plano.getCodigo())
                .status(StatusAssinatura.AGUARDANDO_PAGAMENTO)
                .inicio(clock.instant().atZone(Periodos.FUSO).toLocalDate())
                .precoAplicado(plano.getPrecoMensal())
                .vouchersMesAplicado(plano.getVouchersMes())
                .build();
        try {
            assinaturas.saveAndFlush(nova);
            pagamentos.emitir(nova,nova.getInicio());
            return nova;
        } catch (DataIntegrityViolationException e) {
            // duas contratações simultâneas: o índice único (uma ATIVA por tutor) barra a segunda
            throw jaAtiva();
        }
    }

    @Override
    @Transactional
    public Assinatura mudar(UUID usuarioId, String planoCodigo) {
        Assinatura atual = assinaturas.findWithLockByUsuarioIdAndStatusNot(usuarioId, StatusAssinatura.CANCELADA)
                .orElseThrow(AssinaturaServiceImpl::semAssinatura);
        exigirContratoLegado(atual);
        if (atual.getStatus() != StatusAssinatura.ATIVA) throw semAssinatura();
        pagamentos.atualizar(atual);
        if (atual.getStatus() != StatusAssinatura.ATIVA) throw semAssinatura();
        var plano = buscarPlano(planoCodigo);
        atual.setPlanoCodigo(plano.getCodigo());
        atual.setPrecoAplicado(plano.getPrecoMensal());
        atual.setVouchersMesAplicado(plano.getVouchersMes());
        return atual;
    }

    @Override
    @Transactional
    public Optional<Assinatura> atual(UUID usuarioId) {
        var assinatura = assinaturas.findWithLockByUsuarioIdAndStatusNot(usuarioId, StatusAssinatura.CANCELADA);
        assinatura.ifPresent(pagamentos::atualizar);
        return assinatura;
    }

    @Override
    @Transactional
    public Assinatura cancelar(UUID usuarioId) {
        Assinatura assinatura = assinaturas.findWithLockByUsuarioIdAndStatusNot(usuarioId, StatusAssinatura.CANCELADA)
                .orElseThrow(AssinaturaServiceImpl::semAssinatura);
        exigirContratoLegado(assinatura);
        assinatura.setStatus(StatusAssinatura.CANCELADA);
        assinatura.setFim(clock.instant().atZone(Periodos.FUSO).toLocalDate());
        return assinatura;
    }

    @Override
    @Transactional
    public Cotas cotas(UUID usuarioId) {
        Assinatura assinatura = atual(usuarioId).orElseThrow(AssinaturaServiceImpl::semAssinatura);
        Plano plano = planos.findWithServicosByCodigo(assinatura.getPlanoCodigo())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.PLAN_NOT_FOUND,
                        "Plano da assinatura não encontrado"));
        return cotasDe(assinatura, plano);
    }

    @Override
    public Cotas cotasDe(Assinatura assinatura, Plano plano) {
        return cotasDe(assinatura, plano, Periodos.mesReferencia(clock.instant()));
    }

    @Override
    public Cotas cotasDe(Assinatura assinatura, Plano plano, LocalDate mes) {
        int total = assinatura.getVouchersMesAplicado() != null
                ? assinatura.getVouchersMesAplicado()
                : plano.getVouchersMes();
        long usadas = consumos.countByUsuarioIdAndMesReferenciaAndStatus(
                assinatura.getUsuarioId(), mes, StatusConsumo.VALIDADO);
        List<String> servicos = plano.getServicos().stream().map(Servico::getCodigo).sorted().toList();
        return new Cotas(assinatura.getPlanoCodigo(), mes, total, usadas, assinatura.getStatus() == StatusAssinatura.ATIVA ? Math.max(0L, total - usadas) : 0L, servicos);
    }

    private static ApiException semAssinatura() {
        return new ApiException(HttpStatus.NOT_FOUND, CodigoErro.SUBSCRIPTION_REQUIRED,
                "Você não tem assinatura ativa");
    }

    Plano buscarPlano(String codigo) {
        return planos.findWithServicosByCodigo(codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.PLAN_NOT_FOUND, "Plano não encontrado"));
    }

    private static void exigirContratoLegado(Assinatura assinatura) {
        if (assinatura.getUnidadeAdesaoId() != null) {
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.ENROLLMENT_CHANGE_UNAVAILABLE,
                    "A troca e o cancelamento da adesão pela loja ainda não estão disponíveis");
        }
    }

    static ApiException jaAtiva() {
        return new ApiException(HttpStatus.CONFLICT, CodigoErro.SUBSCRIPTION_ALREADY_ACTIVE,
                "Você já tem uma assinatura ou solicitação em andamento");
    }
}
