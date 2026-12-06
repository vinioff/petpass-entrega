package com.petpass.api;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.domain.service.AssinaturaService;
import com.petpass.api.domain.util.Periodos;
import com.petpass.api.infra.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties="PAGAMENTO_MODO=simulado")
@Transactional
class CotaPorTutorTest {
    @Autowired UsuarioRepository usuarios;
    @Autowired AssinaturaService assinaturas;
    @Autowired JdbcClient db;
    @Autowired Clock clock;
    @Autowired com.petpass.api.application.assinaturas.Pagamentos pagamentos;

    private void pagar(UUID tutor) { pagamentos.simular(tutor,pagamentos.listar(tutor).getFirst().id()); }

    @Test
    void consumoContinuaContandoDepoisDeRecontratarETrocar() {
        var tutor = usuarios.saveAndFlush(Usuario.builder().nome("Tutor teste").authUid(UUID.randomUUID().toString())
                .email(UUID.randomUUID()+"@example.test").papel(Papel.TUTOR).status(StatusUsuario.ATIVO).build());
        var contrato = assinaturas.contratar(tutor.getId(), "SILVER");
        pagar(tutor.getId());
        UUID loja = db.sql("INSERT INTO estabelecimentos(nome,categoria) VALUES ('Loja teste','PET_SHOP') RETURNING id")
                .query(UUID.class).single();
        UUID checkin = db.sql("""
                INSERT INTO checkin_sessoes(estabelecimento_id,servico_codigo,token,codigo,status,expira_em)
                VALUES (:loja,'BANHO',:token,'00123','CONSUMIDO',now()) RETURNING id
                """).param("loja",loja).param("token",UUID.randomUUID().toString()).query(UUID.class).single();
        db.sql("""
                INSERT INTO consumos(checkin_id,assinatura_id,usuario_id,estabelecimento_id,servico_codigo,mes_referencia)
                VALUES (:checkin,:assinatura,:usuario,:loja,'BANHO',:mes)
                """).param("checkin",checkin).param("assinatura",contrato.getId()).param("usuario",tutor.getId())
                .param("loja",loja).param("mes",Periodos.mesReferencia(clock.instant())).update();
        assertEquals(1, assinaturas.cotas(tutor.getId()).restantes());
        assinaturas.cancelar(tutor.getId());
        assinaturas.contratar(tutor.getId(), "SILVER");
        pagar(tutor.getId());
        assertEquals(1, assinaturas.cotas(tutor.getId()).restantes());
        assinaturas.mudar(tutor.getId(), "GOLD");
        assertEquals(1, assinaturas.cotas(tutor.getId()).usadas());
        assertEquals(2, assinaturas.cotas(tutor.getId()).restantes());
    }
}
