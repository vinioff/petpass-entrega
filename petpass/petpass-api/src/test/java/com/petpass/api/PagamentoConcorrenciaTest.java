package com.petpass.api;

import com.petpass.api.application.assinaturas.*;
import com.petpass.api.domain.enums.StatusAssinatura;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.env.MockEnvironment;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="PAGAMENTO_MODO=simulado")
class PagamentoConcorrenciaTest {
    @Autowired JdbcClient db;
    @Autowired Pagamentos pagamentos;
    @Autowired AssinaturaService contratos;
    @Autowired CheckinService checkins;
    @Autowired AtendimentoService atendimentos;

    UUID tutor() {
        String uid = UUID.randomUUID().toString();
        return db.sql("INSERT INTO usuarios(auth_uid,nome,email,papel) VALUES (:uid,'Teste',:email,'TUTOR') RETURNING id")
            .param("uid",uid).param("email",uid+"@example.test").query(UUID.class).single();
    }
    UUID loja() {
        return db.sql("INSERT INTO estabelecimentos(nome,categoria) VALUES ('Teste','PET_SHOP') RETURNING id").query(UUID.class).single();
    }

    @Test
    void pagamentoRenovacaoEAtraso() {
        UUID tutor=tutor(), loja=loja();
        var a=contratos.contratar(tutor,"SILVER");
        var p=pagamentos.listar(tutor).getFirst();
        assertEquals(StatusAssinatura.AGUARDANDO_PAGAMENTO,a.getStatus());
        String token=checkins.gerar(loja,"BANHO").token();
        assertThrows(ApiException.class,()->checkins.resgatar(tutor,token));
        assertThrows(ApiException.class,()->pagamentos.simular(tutor,UUID.randomUUID()));
        pagamentos.simular(tutor,p.id());
        pagamentos.simular(tutor,p.id());
        assertEquals(1,pagamentos.listar(tutor).size());
        assertEquals(1,checkins.resgatar(tutor,token).cotaRestante());
        contratos.mudar(tutor,"GOLD");
        db.sql("UPDATE assinaturas SET proxima_renovacao=current_date-8 WHERE id=:id").param("id",a.getId()).update();
        pagamentos.renovar();
        pagamentos.renovar();
        var faturas=pagamentos.listar(tutor);
        assertEquals(2,faturas.size());
        var vencida=faturas.stream().filter(f->f.status().equals("VENCIDA")).findFirst().orElseThrow();
        assertEquals(0,new java.math.BigDecimal("119.90").compareTo(vencida.valor()));
        assertEquals(StatusAssinatura.INADIMPLENTE,contratos.atual(tutor).orElseThrow().getStatus());
        String outro=checkins.gerar(loja,"BANHO").token();
        assertThrows(ApiException.class,()->checkins.resgatar(tutor,outro));
        pagamentos.simular(tutor,vencida.id());
        assertEquals(1,checkins.resgatar(tutor,outro).cotaRestante());
        contratos.cancelar(tutor);
        assertThrows(ApiException.class,()->pagamentos.simular(tutor,p.id()));
    }

    List<Boolean> simultaneas(Callable<?> primeira,Callable<?> segunda) throws Exception {
        var inicio=new CyclicBarrier(2);
        try (var executor=Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> resultados=new ArrayList<>();
            for (var chamada:List.of(primeira,segunda)) resultados.add(executor.submit(()->{
                inicio.await(5,TimeUnit.SECONDS);
                try { chamada.call(); return true; } catch (ApiException e) {return false;}
            }));
            return List.of(resultados.get(0).get(10,TimeUnit.SECONDS),resultados.get(1).get(10,TimeUnit.SECONDS));
        }
    }

    @Test
    void umResgatePorCodigoUltimaCotaECancelamento() throws Exception {
        UUID tutor=tutor(), loja=loja();
        contratos.contratar(tutor,"SILVER");
        pagamentos.simular(tutor,pagamentos.listar(tutor).getFirst().id());
        var primeiro=checkins.gerar(loja,"BANHO").sessao().getCodigo();
        assertEquals(List.of(true,true),simultaneas(()->checkins.resgatar(tutor,primeiro),()->checkins.resgatar(tutor,primeiro)));
        assertEquals(1,contratos.cotas(tutor).usadas());
        var segundo=checkins.gerar(loja,"BANHO").token();
        var terceiro=checkins.gerar(loja,"BANHO").token();
        assertEquals(1,Collections.frequency(simultaneas(()->checkins.resgatar(tutor,segundo),()->checkins.resgatar(tutor,terceiro)),true));
        assertEquals(0,contratos.cotas(tutor).restantes());
        var consumo=checkins.resgatar(tutor,primeiro).consumoId();
        assertEquals(1,Collections.frequency(simultaneas(()->atendimentos.cancelar(loja,consumo,tutor,"teste"),
            ()->atendimentos.cancelar(loja,consumo,tutor,"teste")),true));
        assertEquals(1,contratos.cotas(tutor).restantes());
    }

    @Test
    void modoProducao() {
        var env=new MockEnvironment(); env.setActiveProfiles("prod");
        assertThrows(IllegalStateException.class,()->new GatewaySimulado("simulado",false,env));
        assertFalse(new GatewaySimulado("desligado",false,env).permiteSimular());
    }
}
