package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.Imagem;

import java.util.Optional;
import java.util.UUID;

public interface ImagemService {

    /** Valida (tamanho e formato pelos bytes) e grava a imagem. */
    Imagem salvar(byte[] bytes);

    Optional<Imagem> buscar(UUID id);

    void remover(UUID id);
}
