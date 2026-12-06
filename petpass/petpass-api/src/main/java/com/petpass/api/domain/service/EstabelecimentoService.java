package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import com.petpass.api.domain.enums.TipoImagemLoja;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EstabelecimentoService {

    Optional<Estabelecimento> getById(UUID id);

    List<Estabelecimento> search(CategoriaEstabelecimento categoria, String query);

    List<Estabelecimento> nearby(double latitude, double longitude, double raioKm);

    /** A loja de um lojista (cada lojista tem uma). */
    Optional<Estabelecimento> buscarPorProprietario(UUID proprietarioId);

    /** Cadastro da loja pelo lojista. A loja nasce inativa (credenciamento pendente). */
    Estabelecimento criar(UUID proprietarioId, String nome, String cnpj, CategoriaEstabelecimento categoria,
                          String endereco, String telefone, com.petpass.api.application.estabelecimento.DadosLoja dados);

    Estabelecimento atualizarDados(UUID id, com.petpass.api.application.estabelecimento.DadosLoja dados);

    Estabelecimento removerImagem(UUID id, TipoImagemLoja tipo);

    /** Troca a logo ou a capa da loja e apaga a imagem anterior. */
    Estabelecimento atualizarImagem(UUID id, TipoImagemLoja tipo, byte[] bytes);
}
