package com.petpass.tutor;

import com.petpass.tutor.models.Petshop;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class CatalogoLojas {
    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARADORES = Pattern.compile("[^\\p{L}\\p{N}]+");

    static final class Parceiro {
        private String id;
        private String nome;
        private String endereco;
    }

    static final class Item {
        final String nome;
        final String endereco;
        final Petshop agendamento;

        Item(String nome, String endereco, Petshop agendamento) {
            this.nome = nome;
            this.endereco = endereco;
            this.agendamento = agendamento;
        }
    }

    private CatalogoLojas() {}

    static List<Item> combinar(List<Parceiro> parceiros, List<Petshop> legadas) {
        List<Item> lojas = new ArrayList<>();
        Set<Petshop> vinculadas = new HashSet<>();
        for (Parceiro parceiro : parceiros) {
            if (parceiro == null || parceiro.id == null || parceiro.nome == null) continue;
            Petshop agendamento = legadas.stream()
                    .filter(loja -> !vinculadas.contains(loja) && mesmaUnidade(parceiro, loja))
                    .findFirst().orElse(null);
            if (agendamento != null) vinculadas.add(agendamento);
            lojas.add(new Item(parceiro.nome, parceiro.endereco, agendamento));
        }
        for (Petshop loja : legadas) {
            if (!vinculadas.contains(loja)) {
                lojas.add(new Item(loja.getNome(), loja.getEndereco(), loja));
            }
        }
        return lojas;
    }

    private static boolean mesmaUnidade(Parceiro parceiro, Petshop loja) {
        if (parceiro.id.equals(loja.getId())) return true;
        String endereco = normalizar(parceiro.endereco);
        return !endereco.isEmpty() && endereco.equals(normalizar(loja.getEndereco()))
                && normalizar(parceiro.nome).equals(normalizar(loja.getNome()));
    }

    static List<Item> filtrar(List<Item> lojas, String termo) {
        String busca = normalizar(termo);
        if (busca.isEmpty()) return lojas;
        List<Item> filtradas = new ArrayList<>();
        for (Item loja : lojas) {
            if (normalizar(loja.nome).contains(busca) || normalizar(loja.endereco).contains(busca)) {
                filtradas.add(loja);
            }
        }
        return filtradas;
    }

    private static String normalizar(String texto) {
        if (texto == null) return "";
        String decomposto = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        String semAcentos = ACENTOS.matcher(decomposto).replaceAll("");
        return SEPARADORES.matcher(semAcentos).replaceAll(" ").trim();
    }
}
