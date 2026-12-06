package com.petpass.api;

import com.jayway.jsonpath.JsonPath;
import com.petpass.api.application.assinaturas.Pagamentos;
import com.petpass.api.application.planos.PlanoDTO;
import com.petpass.api.application.planos.PlanosController;
import com.petpass.api.application.usuarios.Privacidade;
import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.domain.service.AssinaturaService;
import com.petpass.api.infra.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "PAGAMENTO_MODO=simulado")
@AutoConfigureMockMvc
@Transactional
class CatalogoCheckinTest {
    @Autowired MockMvc mvc;
    @Autowired PlanosController planos;
    @Autowired JdbcClient db;
    @Autowired UsuarioRepository usuarios;
    @Autowired AssinaturaService assinaturas;
    @Autowired Pagamentos pagamentos;
    @Autowired PlatformTransactionManager transacoes;
    @MockitoBean(name = "jwtDecoder") JwtDecoder decoder;
    private UUID lojistaId;

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            SILVER | 89.90  | 2 | BANHO,TOSA_HIGIENICA,CORTE_UNHAS,ESCOVACAO_PELAGEM
            GOLD | 119.90 | 3 | BANHO,TOSA_HIGIENICA,TOSA_GERAL,CORTE_UNHAS,ESCOVACAO_PELAGEM,BANHO_SECO,HIDRATACAO_PELAGEM
            PLATINUM | 179.90 | 5 | BANHO,TOSA_HIGIENICA,TOSA_ESTILIZADA,CORTE_UNHAS,ESCOVACAO_PELAGEM,BANHO_SECO,HIDRATACAO_PELAGEM,DESEMBOLO_PELAGEM
            """)
    void catalogoPreservaPrecoCotaEIncluiOsServicosDoPlano(String plano, String preco, int cota, String codigos) {
        var dto = planos.list().stream().filter(p -> p.getCodigo().equals(plano)).findFirst().orElseThrow();
        assertThat(dto.getPrecoMensal()).isEqualByComparingTo(preco);
        assertThat(dto.getVouchersMes()).isEqualTo(cota);
        assertThat(dto.getServicos()).extracting(PlanoDTO.ServicoDTO::codigo)
                .containsExactlyInAnyOrderElementsOf(List.of(codigos.split(",")));
    }

    @ParameterizedTest
    @CsvSource({
            "PLATINUM,DESEMBOLO_PELAGEM,Desembolo da pelagem,5",
            "SILVER,BANHO,Banho,2",
            "SILVER,TOSA_HIGIENICA,Tosa Higiênica,2",
            "GOLD,TOSA_GERAL,Tosa Geral,3",
            "PLATINUM,TOSA_ESTILIZADA,Tosa Estilizada,5"
    })
    void resgateValidoConsomeUmVoucher(String plano, String servico, String nome, int cota) throws Exception {
        var tutor = tutorComPlano(plano);
        var qr = gerarQr(lojaAtiva(), servico);
        mvc.perform(post("/v1/tutor/check-ins/resgatar").header("Authorization", bearer(tutor))
                        .contentType(APPLICATION_JSON).content("{\"token\":\"" + qr + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.servico").value(nome))
                .andExpect(jsonPath("$.cotaRestante").value(cota - 1));
        conferirCota(tutor, 1, cota - 1);
    }

    @Test
    void resgateComPlanoInelegivelRecusaSemConsumirVoucher() throws Exception {
        var tutor = tutorComPlano("GOLD");
        var qr = gerarQr(lojaAtiva(), "DESEMBOLO_PELAGEM");
        mvc.perform(post("/v1/tutor/check-ins/resgatar").header("Authorization", bearer(tutor))
                        .contentType(APPLICATION_JSON).content("{\"token\":\"" + qr + "\"}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("SERVICE_NOT_INCLUDED"));
        conferirCota(tutor, 0, 3);
    }

    private void conferirCota(Usuario tutor, int usadas, int restantes) throws Exception {
        mvc.perform(get("/v1/tutor/cotas").header("Authorization", bearer(tutor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usadas").value(usadas))
                .andExpect(jsonPath("$.restantes").value(restantes));
    }

    private String gerarQr(Usuario lojista, String servico) throws Exception {
        var resposta = mvc.perform(post("/v1/estabelecimento/check-ins").header("Authorization", bearer(lojista))
                        .contentType(APPLICATION_JSON).content("{\"servico\":\"" + servico + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.servico").value(servico))
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.token");
    }

    private Usuario lojaAtiva() {
        var transacao = new TransactionTemplate(transacoes);
        transacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // A geração do check-in suspende a transação corrente e precisa de uma loja já confirmada.
        var lojista = transacao.execute(status -> {
            var conta = usuario(Papel.LOJISTA);
            db.sql("""
                    INSERT INTO estabelecimentos(nome, categoria, proprietario_id, ativo)
                    VALUES ('Loja de teste', 'PET_SHOP', :lojista, true)
                    """).param("lojista", conta.getId()).update();
            return conta;
        });
        lojistaId = lojista.getId();
        return lojista;
    }

    @AfterTransaction
    void removerLojaDeTeste() {
        if (lojistaId == null) return;
        new TransactionTemplate(transacoes).executeWithoutResult(status -> {
            db.sql("""
                    DELETE FROM checkin_sessoes WHERE estabelecimento_id IN
                    (SELECT id FROM estabelecimentos WHERE proprietario_id = :lojista)
                    """).param("lojista", lojistaId).update();
            db.sql("DELETE FROM estabelecimentos WHERE proprietario_id = :lojista").param("lojista", lojistaId).update();
            db.sql("DELETE FROM usuarios WHERE id = :lojista").param("lojista", lojistaId).update();
        });
    }

    private Usuario tutorComPlano(String plano) {
        var tutor = usuario(Papel.TUTOR);
        assinaturas.contratar(tutor.getId(), plano);
        pagamentos.simular(tutor.getId(), pagamentos.listar(tutor.getId()).getFirst().id());
        return tutor;
    }

    private Usuario usuario(Papel papel) {
        var uid = UUID.randomUUID().toString();
        return usuarios.saveAndFlush(Usuario.builder().nome("Conta de teste").authUid(uid)
                .email(uid + "@example.test").papel(papel).status(StatusUsuario.ATIVO)
                .termosVersao(Privacidade.VERSAO).build());
    }

    private String bearer(Usuario usuario) {
        var uid = usuario.getAuthUid();
        when(decoder.decode(uid)).thenReturn(Jwt.withTokenValue(uid).header("alg", "RS256").subject(uid).build());
        return "Bearer " + uid;
    }
}
