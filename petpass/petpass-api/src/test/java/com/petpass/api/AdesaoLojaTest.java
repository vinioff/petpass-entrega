package com.petpass.api;

import com.jayway.jsonpath.JsonPath;
import com.petpass.api.application.assinaturas.Pagamentos;
import com.petpass.api.application.usuarios.Privacidade;
import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.infra.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "PAGAMENTO_MODO=simulado")
@AutoConfigureMockMvc
class AdesaoLojaTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired UsuarioRepository usuarios;
    @Autowired Pagamentos pagamentos;
    @MockitoBean(name = "jwtDecoder") JwtDecoder decoder;

    private String tutor;
    private Loja credenciada;
    private final List<UUID> contas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        tutor = token(conta(Papel.TUTOR));
        credenciada = loja("Unidade Centro", true);
    }

    @AfterEach
    void removerDadosDeTeste() {
        if (contas.isEmpty()) return;
        db.sql("DELETE FROM consumos WHERE usuario_id IN (:ids)").param("ids", contas).update();
        db.sql("""
                DELETE FROM checkin_sessoes WHERE estabelecimento_id IN
                    (SELECT id FROM estabelecimentos WHERE proprietario_id IN (:ids))
                """).param("ids", contas).update();
        db.sql("""
                DELETE FROM pagamentos WHERE assinatura_id IN (SELECT id FROM assinaturas WHERE usuario_id IN (:ids))
                """).param("ids", contas).update();
        db.sql("DELETE FROM assinaturas WHERE usuario_id IN (:ids)").param("ids", contas).update();
        db.sql("DELETE FROM estabelecimentos WHERE proprietario_id IN (:ids)").param("ids", contas).update();
        db.sql("DELETE FROM usuarios WHERE id IN (:ids)").param("ids", contas).update();
    }

    @Test
    void listaLojasAprovadasMesmoSemPinoERecusaSolicitacaoParaLojaPendente() throws Exception {
        var pendente = loja("Unidade em análise", false);
        mvc.perform(get("/v1/tutor/adesoes/lojas").header("Authorization", tutor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[?(@.id == '%s')].telefone", credenciada.id()).value(hasItem("(11) 0000-0000")))
                .andExpect(jsonPath("$.itens[*].id").value(not(hasItem(pendente.id().toString()))));
        solicitar(pendente.id(), "SILVER").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("MERCHANT_NOT_ACTIVE"));
    }

    @Test
    void pedidoRepetidoPreservaAdesaoEDeixaVouchersBloqueados() throws Exception {
        String id = solicitarSilver();
        solicitar(credenciada.id(), "SILVER").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        solicitar(credenciada.id(), "GOLD").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBSCRIPTION_ALREADY_ACTIVE"));
        mvc.perform(get("/v1/tutor/assinatura").header("Authorization", tutor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("AGUARDANDO_ATIVACAO"))
                .andExpect(jsonPath("$.unidade.nome").value("Unidade Centro"));
        conferirSaldo(0);
        var qr = qr(credenciada.token());
        resgatar(qr).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SUBSCRIPTION_REQUIRED"));
        conferirSemCobranca(id);
    }

    @Test
    void pedidosSimultaneosRetornamUmaUnicaAdesao() throws Exception {
        var inicio = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var primeiro = executor.submit(() -> { inicio.await(); return solicitar(credenciada.id(), "SILVER"); });
            var segundo = executor.submit(() -> { inicio.await(); return solicitar(credenciada.id(), "SILVER"); });
            inicio.countDown();
            var a = primeiro.get().andReturn().getResponse();
            var b = segundo.get().andReturn().getResponse();
            assertThat(List.of(a.getStatus(), b.getStatus())).containsExactlyInAnyOrder(201, 200);
            assertThat(JsonPath.<String>read(a.getContentAsString(), "$.id"))
                    .isEqualTo(JsonPath.<String>read(b.getContentAsString(), "$.id"));
        }
    }

    @Test
    void outraLojaNaoVeNemAtivaSolicitacao() throws Exception {
        String id = solicitarSilver();
        var outra = loja("Outra unidade", true);
        mvc.perform(get("/v1/estabelecimento/adesoes").header("Authorization", outra.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens").isEmpty());
        ativar(outra.token(), id).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENROLLMENT_NOT_FOUND"));
        mvc.perform(get("/v1/estabelecimento/adesoes").header("Authorization", credenciada.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens[0].id").value(id))
                .andExpect(jsonPath("$.itens[0].tutorNome").value("Tutor de teste"));
        conferirSaldo(0);
    }

    @Test
    void ativacaoLiberaCotaNaRedeERepeticaoNaoRecompoeSaldoNemGeraCobranca() throws Exception {
        String id = solicitarSilver();
        ativar(credenciada.token(), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.status").value("ATIVA"));
        conferirSaldo(2);
        var outra = loja("Unidade de atendimento", true);
        resgatar(qr(outra.token())).andExpect(status().isOk()).andExpect(jsonPath("$.cotaRestante").value(1));
        ativar(credenciada.token(), id).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        conferirSaldo(1);
        pagamentos.renovar();
        conferirSemCobranca(id);
        mvc.perform(get("/v1/tutor/pagamentos").header("Authorization", tutor))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(post("/v1/tutor/pagamentos/{id}/simular", UUID.randomUUID()).header("Authorization", tutor))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PAYMENT_NOT_FOUND"));
        mvc.perform(put("/v1/tutor/assinatura").header("Authorization", tutor)
                        .contentType(APPLICATION_JSON).content("{\"planoCodigo\":\"GOLD\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENROLLMENT_CHANGE_UNAVAILABLE"));
        mvc.perform(post("/v1/tutor/assinatura/cancelar").header("Authorization", tutor))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENROLLMENT_CHANGE_UNAVAILABLE"));
        conferirSaldo(1);
    }

    private String solicitarSilver() throws Exception {
        return JsonPath.read(solicitar(credenciada.id(), "SILVER").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_ATIVACAO"))
                .andExpect(jsonPath("$.unidade.id").value(credenciada.id().toString()))
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions solicitar(UUID lojaId, String plano) throws Exception {
        return mvc.perform(post("/v1/tutor/adesoes").header("Authorization", tutor).contentType(APPLICATION_JSON)
                .content("""
                        {"planoCodigo":"%s","lojaId":"%s"}
                        """.formatted(plano, lojaId)));
    }

    private ResultActions ativar(String lojista, String id) throws Exception {
        return mvc.perform(post("/v1/estabelecimento/adesoes/{id}/ativar", id).header("Authorization", lojista));
    }

    private void conferirSaldo(int saldo) throws Exception {
        mvc.perform(get("/v1/tutor/cotas").header("Authorization", tutor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.restantes").value(saldo));
    }

    private void conferirSemCobranca(String id) {
        assertThat(db.sql("SELECT count(*) FROM pagamentos WHERE assinatura_id=:id")
                .param("id", UUID.fromString(id)).query(Long.class).single()).isZero();
    }

    private String qr(String lojista) throws Exception {
        return JsonPath.read(mvc.perform(post("/v1/estabelecimento/check-ins").header("Authorization", lojista)
                        .contentType(APPLICATION_JSON).content("{\"servico\":\"BANHO\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    private ResultActions resgatar(String qr) throws Exception {
        return mvc.perform(post("/v1/tutor/check-ins/resgatar").header("Authorization", tutor)
                .contentType(APPLICATION_JSON).content("{\"token\":\"" + qr + "\"}"));
    }

    private Usuario conta(Papel papel) {
        String uid = UUID.randomUUID().toString();
        var conta = usuarios.saveAndFlush(Usuario.builder().authUid(uid).email(uid + "@example.test")
                .nome(papel == Papel.TUTOR ? "Tutor de teste" : "Lojista de teste").papel(papel)
                .status(StatusUsuario.ATIVO).termosVersao(Privacidade.VERSAO).build());
        contas.add(conta.getId());
        return conta;
    }

    private Loja loja(String nome, boolean aprovada) {
        var usuario = conta(Papel.LOJISTA);
        UUID id = db.sql("""
                INSERT INTO estabelecimentos (nome,categoria,proprietario_id,ativo,endereco,telefone)
                VALUES (:nome,'PET_SHOP',:dono,:ativo,'Rua Exemplo, 100','(11) 0000-0000') RETURNING id
                """).param("nome", nome).param("dono", usuario.getId()).param("ativo", aprovada)
                .query(UUID.class).single();
        return new Loja(id, token(usuario));
    }

    private String token(Usuario conta) {
        String uid = conta.getAuthUid();
        when(decoder.decode(uid)).thenReturn(Jwt.withTokenValue(uid).subject(uid).header("alg", "RS256").build());
        return "Bearer " + uid;
    }

    private record Loja(UUID id, String token) {}
}
