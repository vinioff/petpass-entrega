package com.petpass.tutor;

import com.google.gson.Gson;
import com.petpass.tutor.models.Petshop;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class CatalogoLojasTest {
    @Test
    public void encontraParceiroSemDependerDeCadastroNoFirestoreOuEndereco() {
        CatalogoLojas.Parceiro parceiro = new Gson().fromJson(
                "{\"id\":\"parceiro-api\",\"nome\":\"Pet Shop Exemplo\",\"endereco\":null}",
                CatalogoLojas.Parceiro.class);

        List<CatalogoLojas.Item> lojas = CatalogoLojas.combinar(List.of(parceiro),
                List.of(legada("loja-legada", "Loja Legada Exemplo", "Avenida Exemplo")));

        List<CatalogoLojas.Item> filtradas = CatalogoLojas.filtrar(lojas, "  PET SHOP EXEMPLO ");
        assertEquals(1, filtradas.size());
        assertEquals("Pet Shop Exemplo", filtradas.get(0).nome);
        assertNull(filtradas.get(0).agendamento);
        assertEquals("Loja Legada Exemplo", CatalogoLojas.filtrar(lojas, "avenida").get(0).nome);
    }

    @Test
    public void combinaMesmaUnidadeSemPerderIdentidadeDeAgendamento() {
        CatalogoLojas.Parceiro unidade = new Gson().fromJson(
                "{\"id\":\"unidade-api\",\"nome\":\"Pet São Exemplo\",\"endereco\":\"Rua São Exemplo, 10\"}",
                CatalogoLojas.Parceiro.class);
        Petshop duplicada = legada("unidade-firestore", "Pet Sao Exemplo", "Rua Sao Exemplo 10");
        Petshop outraUnidade = legada("unidade-outra", "Pet Sao Exemplo", "Rua São Exemplo, 20");

        List<CatalogoLojas.Item> lojas = CatalogoLojas.combinar(List.of(unidade),
                List.of(duplicada, outraUnidade));

        assertEquals(2, lojas.size());
        assertEquals("Pet São Exemplo", lojas.get(0).nome);
        assertEquals("Rua São Exemplo, 10", lojas.get(0).endereco);
        assertSame(duplicada, lojas.get(0).agendamento);
        assertSame(outraUnidade, lojas.get(1).agendamento);
    }

    private static Petshop legada(String id, String nome, String endereco) {
        Petshop loja = new Petshop();
        loja.setId(id);
        loja.setNome(nome);
        loja.setEndereco(endereco);
        return loja;
    }
}
