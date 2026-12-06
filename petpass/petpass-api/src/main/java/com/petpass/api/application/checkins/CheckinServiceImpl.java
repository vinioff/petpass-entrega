package com.petpass.api.application.checkins;

import com.petpass.api.application.atendimentos.AtendimentoNaoEncontrado;
import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.entity.CheckinSessao;
import com.petpass.api.domain.entity.Consumo;
import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.entity.Plano;
import com.petpass.api.domain.entity.Servico;
import com.petpass.api.domain.enums.StatusAssinatura;
import com.petpass.api.domain.enums.StatusCheckin;
import com.petpass.api.domain.enums.StatusConsumo;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.projection.CheckinDetalhe;
import com.petpass.api.domain.projection.Cotas;
import com.petpass.api.domain.projection.Resgate;
import com.petpass.api.domain.projection.SessaoGerada;
import com.petpass.api.domain.service.AssinaturaService;
import com.petpass.api.domain.service.CheckinService;
import com.petpass.api.domain.service.UsuarioService;
import com.petpass.api.domain.util.Codigos;
import com.petpass.api.domain.util.Nomes;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.AssinaturaRepository;
import com.petpass.api.infra.repository.CheckinSessaoRepository;
import com.petpass.api.infra.repository.ConsumoRepository;
import com.petpass.api.infra.repository.EstabelecimentoRepository;
import com.petpass.api.infra.repository.PlanoRepository;
import com.petpass.api.infra.repository.ServicoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CheckinServiceImpl implements CheckinService {

    /** Validade do check-in, contada pelo relógio do servidor. */
    static final Duration VALIDADE = Duration.ofMinutes(2);

    /** Janela em que repetir o mesmo resgate (toque duplo) devolve o mesmo resultado em vez de erro. */
    private static final Duration JANELA_REPETICAO = Duration.ofMinutes(10);

    private static final int TENTATIVAS_DE_GERACAO = 5;

    private final CheckinSessaoRepository sessoes;
    private final ConsumoRepository consumos;
    private final EstabelecimentoRepository lojas;
    private final ServicoRepository servicos;
    private final AssinaturaRepository assinaturas;
    private final com.petpass.api.application.assinaturas.Pagamentos pagamentos;
    private final PlanoRepository planos;
    private final UsuarioService usuarios;
    private final AssinaturaService assinaturaService;
    private final Clock clock;

    // ------------------------------------------------------------------ lojista

    /**
     * Sem transação externa de propósito: cada save confirma sozinho, e uma colisão de código (índice único)
     * não deixa a transação abortada, então dá para tentar outro código.
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public SessaoGerada gerar(UUID estabelecimentoId, String servicoCodigo) {
        Estabelecimento loja = lojas.findById(estabelecimentoId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.MERCHANT_NOT_FOUND,
                        "Loja não encontrada"));
        if (!Boolean.TRUE.equals(loja.getAtivo())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, CodigoErro.MERCHANT_NOT_ACTIVE,
                    "Sua loja ainda não foi aprovada");
        }

        String codigoServico = servicoCodigo == null ? "" : servicoCodigo.trim().toUpperCase();
        Servico servico = servicos.findById(codigoServico)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, CodigoErro.SERVICE_NOT_FOUND,
                        "Serviço não encontrado"));

        Instant agora = clock.instant();
        sessoes.expirarVencidos(agora);

        for (int i = 0; i < TENTATIVAS_DE_GERACAO; i++) {
            String token = Codigos.novoToken();
            CheckinSessao nova = CheckinSessao.builder()
                    .estabelecimentoId(loja.getId())
                    .servicoCodigo(servico.getCodigo())
                    .tokenHash(Codigos.hash(token))
                    .codigo(proximoCodigoLivre())
                    .expiraEm(agora.plus(VALIDADE))
                    .status(StatusCheckin.PENDENTE)
                    .build();
            try {
                return new SessaoGerada(sessoes.saveAndFlush(nova), token);
            } catch (DataIntegrityViolationException e) {
                // outro check-in pegou o mesmo código no mesmo instante: sorteia de novo
            }
        }
        throw indisponivel();
    }

    @Override
    public CheckinDetalhe detalhar(UUID estabelecimentoId, UUID checkinId) {
        CheckinSessao sessao = sessoes.findByIdAndEstabelecimentoId(checkinId, estabelecimentoId)
                .orElseThrow(AtendimentoNaoEncontrado::checkin);
        Instant agora = clock.instant();
        StatusCheckin efetivo = sessao.getStatus() == StatusCheckin.PENDENTE && !sessao.getExpiraEm().isAfter(agora)
                ? StatusCheckin.EXPIRADO
                : sessao.getStatus();

        if (efetivo != StatusCheckin.CONSUMIDO) {
            return new CheckinDetalhe(sessao, efetivo, null, null, null);
        }
        String tutor = usuarios.buscarPorId(sessao.getUsuarioId()).map(u -> Nomes.abreviar(u.getNome())).orElse("");
        Optional<Consumo> consumo = consumos.findByCheckinId(sessao.getId());
        if (consumo.isPresent() && consumo.get().getStatus() == StatusConsumo.CANCELADO) {
            return new CheckinDetalhe(sessao, StatusCheckin.CANCELADO, null, null, null);
        }
        if (consumo.isEmpty()) {
            return new CheckinDetalhe(sessao, efetivo, tutor, null, null);
        }
        Optional<Assinatura> assinatura = assinaturas.findById(consumo.get().getAssinaturaId());
        Long restante = null;
        String plano = null;
        if (assinatura.isPresent()) {
            plano = assinatura.get().getPlanoCodigo();
            Optional<Plano> p = planos.findWithServicosByCodigo(plano);
            if (p.isPresent()) {
                restante = assinaturaService.cotasDe(assinatura.get(), p.get()).restantes();
            }
        }
        return new CheckinDetalhe(sessao, efetivo, tutor, plano, restante);
    }

    @Override
    @Transactional
    public CheckinSessao cancelar(UUID estabelecimentoId, UUID checkinId) {
        CheckinSessao sessao = sessoes.findWithLockByIdAndEstabelecimentoId(checkinId, estabelecimentoId)
                .orElseThrow(AtendimentoNaoEncontrado::checkin);
        switch (sessao.getStatus()) {
            case CANCELADO:
                return sessao; // repetir o cancelamento não muda nada
            case CONSUMIDO:
                throw new ApiException(HttpStatus.CONFLICT, CodigoErro.VOUCHER_ALREADY_USED,
                        "Este check-in já foi resgatado");
            case EXPIRADO:
                throw new ApiException(HttpStatus.CONFLICT, CodigoErro.CHECKIN_EXPIRED, "Este check-in expirou");
            default:
                break;
        }
        Instant agora = clock.instant();
        if (!sessao.getExpiraEm().isAfter(agora)) {
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.CHECKIN_EXPIRED, "Este check-in expirou");
        }
        sessao.setStatus(StatusCheckin.CANCELADO);
        sessao.setCanceladoEm(agora);
        return sessao;
    }

    // -------------------------------------------------------------------- tutor

    @Override
    @Transactional
    public Resgate resgatar(UUID tutorId, String codigoOuToken) {
        String entrada = codigoOuToken == null ? "" : codigoOuToken.trim();
        String digitos = Codigos.soDigitos(entrada);
        Instant entradaEm = clock.instant();

        Optional<CheckinSessao> encontrada;
        if (Codigos.tokenValido(entrada)) {
            encontrada = sessoes.findWithLockByTokenHash(Codigos.hash(entrada));
        } else if (Codigos.codigoValido(digitos)) {
            encontrada = sessoes.findWithLockByCodigoAndStatus(digitos, StatusCheckin.PENDENTE);
            if (encontrada.isEmpty()) {
                Optional<CheckinSessao> repetida = sessoes
                        .findFirstByCodigoAndUsuarioIdAndStatusOrderByConsumidoEmDesc(
                                digitos, tutorId, StatusCheckin.CONSUMIDO)
                        .filter(s -> s.getConsumidoEm() != null
                                && s.getConsumidoEm().isAfter(entradaEm.minus(JANELA_REPETICAO)));
                if (repetida.isPresent()) {
                    return resultadoJaConsumido(repetida.get());
                }
                encontrada = sessoes.findFirstByCodigoAndExpiraEmAfterOrderByCriadoEmDesc(
                        digitos, entradaEm.minus(JANELA_REPETICAO));
                // Uma criação concorrente pode inserir um novo PENDENTE entre as buscas.
                // Só resgate uma sessão pendente obtida sob lock.
                encontrada = encontrada.filter(s -> s.getStatus() != StatusCheckin.PENDENTE);
            }
        } else {
            throw codigoInvalido();
        }

        CheckinSessao sessao = encontrada.orElseThrow(CheckinServiceImpl::codigoInvalido);

        if (sessao.getStatus() == StatusCheckin.CONSUMIDO) {
            if (tutorId.equals(sessao.getUsuarioId())) {
                return resultadoJaConsumido(sessao); // mesma pessoa repetindo: mesmo resultado, nada é cobrado de novo
            }
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.VOUCHER_ALREADY_USED,
                    "Este código já foi utilizado");
        }
        if (sessao.getStatus() == StatusCheckin.CANCELADO) {
            throw new ApiException(HttpStatus.GONE, CodigoErro.CHECKIN_CANCELLED, "Este check-in foi cancelado");
        }
        if (sessao.getStatus() == StatusCheckin.EXPIRADO || !sessao.getExpiraEm().isAfter(clock.instant())) {
            throw new ApiException(HttpStatus.GONE, CodigoErro.CHECKIN_EXPIRED,
                    "Este código expirou. Peça um novo ao estabelecimento");
        }

        // Elegibilidade (tudo no servidor)
        Assinatura assinatura = assinaturas.findWithLockByUsuarioIdAndStatus(tutorId, StatusAssinatura.ATIVA)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        CodigoErro.SUBSCRIPTION_REQUIRED, "Você precisa de uma assinatura ativa"));

        pagamentos.atualizar(assinatura);
        if (assinatura.getStatus() != StatusAssinatura.ATIVA)
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,CodigoErro.SUBSCRIPTION_REQUIRED,"Regularize sua assinatura");
        Estabelecimento loja = lojas.findById(sessao.getEstabelecimentoId())
                .filter(l -> Boolean.TRUE.equals(l.getAtivo()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        CodigoErro.MERCHANT_NOT_ACTIVE, "Este estabelecimento não está ativo"));

        Plano plano = planos.findWithServicosByCodigo(assinatura.getPlanoCodigo())
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        CodigoErro.PLAN_NOT_FOUND, "Plano da assinatura não encontrado"));

        Servico servico = plano.getServicos().stream()
                .filter(s -> s.getCodigo().equals(sessao.getServicoCodigo()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        CodigoErro.SERVICE_NOT_INCLUDED, "Este serviço não está incluído no seu plano"));

        Instant agora = clock.instant();
        if (!sessao.getExpiraEm().isAfter(agora)) {
            throw new ApiException(HttpStatus.GONE, CodigoErro.CHECKIN_EXPIRED, "Este código expirou");
        }
        Cotas antes = assinaturaService.cotasDe(assinatura, plano, Periodos.mesReferencia(agora));
        if (antes.restantes() <= 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, CodigoErro.QUOTA_EXHAUSTED,
                    "Você não possui cotas disponíveis neste mês");
        }

        // Tudo junto ou nada: a sessão, o atendimento e a baixa da cota confirmam na mesma transação.
        Consumo consumo = consumos.saveAndFlush(Consumo.builder()
                .checkinId(sessao.getId())
                .assinaturaId(assinatura.getId())
                .usuarioId(tutorId)
                .estabelecimentoId(loja.getId())
                .servicoCodigo(servico.getCodigo())
                .mesReferencia(antes.mesReferencia())
                .status(StatusConsumo.VALIDADO)
                .build());
        sessao.setStatus(StatusCheckin.CONSUMIDO);
        sessao.setUsuarioId(tutorId);
        sessao.setConsumidoEm(agora);

        Cotas depois = assinaturaService.cotasDe(assinatura, plano, antes.mesReferencia());
        return new Resgate(consumo.getId(), loja.getNome(), servico.getCodigo(), servico.getNome(),
                consumo.getStatus(), depois.total(), depois.restantes(), agora);
    }

    // ------------------------------------------------------------------ apoio

    private Resgate resultadoJaConsumido(CheckinSessao sessao) {
        Consumo consumo = consumos.findByCheckinId(sessao.getId()).orElseThrow(CheckinServiceImpl::codigoInvalido);
        Assinatura assinatura = assinaturas.findById(consumo.getAssinaturaId())
                .orElseThrow(CheckinServiceImpl::codigoInvalido);
        Plano plano = planos.findWithServicosByCodigo(assinatura.getPlanoCodigo())
                .orElseThrow(CheckinServiceImpl::codigoInvalido);
        Estabelecimento loja = lojas.findById(consumo.getEstabelecimentoId())
                .orElseThrow(CheckinServiceImpl::codigoInvalido);
        String nomeServico = servicos.findById(consumo.getServicoCodigo()).map(Servico::getNome)
                .orElse(consumo.getServicoCodigo());
        Cotas cotas = assinaturaService.cotasDe(assinatura, plano);
        return new Resgate(consumo.getId(), loja.getNome(), consumo.getServicoCodigo(), nomeServico,
                consumo.getStatus(), cotas.total(), cotas.restantes(), sessao.getConsumidoEm());
    }

    private String proximoCodigoLivre() {
        for (int i = 0; i < 20; i++) {
            String codigo = Codigos.novoCodigo();
            if (!sessoes.existsByCodigoAndStatus(codigo, StatusCheckin.PENDENTE)) {
                return codigo;
            }
        }
        throw indisponivel();
    }

    private static ApiException codigoInvalido() {
        return new ApiException(HttpStatus.NOT_FOUND, CodigoErro.INVALID_CODE, "Código inválido");
    }

    private static ApiException indisponivel() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, CodigoErro.TEMPORARILY_UNAVAILABLE,
                "Não foi possível gerar o código agora. Tente de novo");
    }
}
