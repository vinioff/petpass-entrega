package com.petpass.api.application.assinaturas;

import com.petpass.api.application.comum.Pagina;
import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.enums.StatusAssinatura;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.AssinaturaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdesoesLoja {
    private static final String COLUNAS_UNIDADE = "l.id, l.nome, l.endereco, l.bairro, l.cidade, l.uf, l.cep, l.telefone";
    private static final String LOJAS_APROVADAS = """
            FROM estabelecimentos l JOIN usuarios u ON u.id = l.proprietario_id
            WHERE l.ativo AND u.papel = 'LOJISTA' AND u.status = 'ATIVO'
            """;

    private final JdbcClient db;
    private final AssinaturaRepository assinaturas;
    private final AssinaturaServiceImpl contratos;
    private final Clock clock;

    public record Unidade(UUID id, String nome, String endereco, String bairro, String cidade, String uf,
                          String cep, String telefone) {}

    public record Solicitacao(UUID id, String tutorNome, String planoCodigo, String planoNome,
                             String status, LocalDate inicio) {}

    public record Pedido(AssinaturaDTO adesao, boolean criado) {}

    public Pagina<Unidade> lojas(int page, int size) {
        long total = db.sql("SELECT count(*) " + LOJAS_APROVADAS).query(Long.class).single();
        var itens = db.sql("SELECT " + COLUNAS_UNIDADE + " " + LOJAS_APROVADAS + """
                ORDER BY l.nome, l.id LIMIT :size OFFSET :offset
                """).param("size", size).param("offset", (long) page * size).query(Unidade.class).list();
        return Pagina.de(itens, page, size, total);
    }

    @Transactional
    public Pedido solicitar(UUID tutorId, String planoCodigo, UUID lojaId) {
        var plano = contratos.buscarPlano(planoCodigo);
        var atual = assinaturas.findByUsuarioIdAndStatusNot(tutorId, StatusAssinatura.CANCELADA);
        if (atual.isPresent()) return repetir(atual.get(), plano.getCodigo(), lojaId);

        Unidade unidade = db.sql("SELECT " + COLUNAS_UNIDADE + " " + LOJAS_APROVADAS + """
                AND l.id = :id FOR SHARE OF l, u
                """).param("id", lojaId).query(Unidade.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, CodigoErro.MERCHANT_NOT_ACTIVE,
                        "Escolha uma loja credenciada e ativa"));

        // A chave parcial também abrange o fluxo legado e resolve solicitações concorrentes no banco.
        var id = db.sql("""
                INSERT INTO assinaturas(usuario_id, plano_codigo, status, inicio, vouchers_mes_aplicado, unidade_adesao_id)
                VALUES (:tutor, :plano, 'AGUARDANDO_ATIVACAO', :dia, :vouchers, :unidade)
                ON CONFLICT (usuario_id) WHERE status <> 'CANCELADA' DO NOTHING RETURNING id
                """).param("tutor", tutorId).param("plano", plano.getCodigo())
                .param("dia", hoje()).param("vouchers", plano.getVouchersMes()).param("unidade", unidade.id())
                .query(UUID.class).optional();
        if (id.isPresent()) {
            return new Pedido(AssinaturaDTO.de(assinaturas.findById(id.get()).orElseThrow(), unidade), true);
        }
        return repetir(assinaturas.findByUsuarioIdAndStatusNot(tutorId, StatusAssinatura.CANCELADA)
                .orElseThrow(AssinaturaServiceImpl::jaAtiva), plano.getCodigo(), lojaId);
    }

    private Pedido repetir(Assinatura atual, String planoCodigo, UUID lojaId) {
        if (!lojaId.equals(atual.getUnidadeAdesaoId()) || !planoCodigo.equals(atual.getPlanoCodigo())) {
            throw AssinaturaServiceImpl.jaAtiva();
        }
        return new Pedido(detalhar(atual), false);
    }

    public AssinaturaDTO detalhar(Assinatura assinatura) {
        if (assinatura.getUnidadeAdesaoId() == null) return AssinaturaDTO.de(assinatura);
        Unidade unidade = db.sql("SELECT " + COLUNAS_UNIDADE + " FROM estabelecimentos l WHERE l.id = :id")
                .param("id", assinatura.getUnidadeAdesaoId()).query(Unidade.class).single();
        return AssinaturaDTO.de(assinatura, unidade);
    }

    public Pagina<Solicitacao> listar(UUID lojaId, int page, int size) {
        long total = db.sql("SELECT count(*) FROM assinaturas WHERE unidade_adesao_id = :loja")
                .param("loja", lojaId).query(Long.class).single();
        var itens = db.sql("""
                SELECT a.id, u.nome AS tutor_nome, a.plano_codigo, p.nome AS plano_nome, a.status, a.inicio
                FROM assinaturas a JOIN usuarios u ON u.id = a.usuario_id JOIN planos p ON p.codigo = a.plano_codigo
                WHERE a.unidade_adesao_id = :loja
                ORDER BY (a.status = 'AGUARDANDO_ATIVACAO') DESC, a.criado_em DESC, a.id
                LIMIT :size OFFSET :offset
                """).param("loja", lojaId).param("size", size).param("offset", (long) page * size)
                .query(Solicitacao.class).list();
        return Pagina.de(itens, page, size, total);
    }

    @Transactional
    public AssinaturaDTO ativar(Estabelecimento loja, UUID id) {
        Unidade unidade = db.sql("SELECT " + COLUNAS_UNIDADE + " " + LOJAS_APROVADAS + """
                AND l.id = :id AND u.id = :dono FOR SHARE OF l, u
                """).param("id", loja.getId()).param("dono", loja.getProprietarioId())
                .query(Unidade.class).optional().orElseThrow(() ->
                        new ApiException(HttpStatus.FORBIDDEN, CodigoErro.MERCHANT_NOT_ACTIVE,
                                "O credenciamento da loja precisa estar ativo"));
        Assinatura adesao = assinaturas.findWithLockByIdAndUnidadeAdesaoId(id, unidade.id())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.ENROLLMENT_NOT_FOUND,
                        "Solicitação não encontrada nesta unidade"));
        if (adesao.getStatus() == StatusAssinatura.AGUARDANDO_ATIVACAO) {
            adesao.setStatus(StatusAssinatura.ATIVA);
            adesao.setInicio(hoje());
        } else if (adesao.getStatus() != StatusAssinatura.ATIVA) {
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.ENROLLMENT_CHANGE_UNAVAILABLE,
                    "Esta adesão não pode ser ativada");
        }
        return AssinaturaDTO.de(adesao, unidade);
    }

    private LocalDate hoje() {
        return LocalDate.ofInstant(clock.instant(), Periodos.FUSO);
    }
}
