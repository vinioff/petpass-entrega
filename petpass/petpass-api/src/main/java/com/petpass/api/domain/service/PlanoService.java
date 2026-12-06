package com.petpass.api.domain.service;

import com.petpass.api.domain.entity.Plano;

import java.util.List;
import java.util.Optional;

public interface PlanoService {

    List<Plano> listAll();

    Optional<Plano> getByCodigo(String codigo);
}
