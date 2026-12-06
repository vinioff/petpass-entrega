package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.Plano;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlanoRepository extends JpaRepository<Plano, String> {

    // EntityGraph: carrega os serviços junto (open-in-view está desligado, então não há carga preguiçosa depois).
    @EntityGraph(attributePaths = "servicos")
    List<Plano> findAllByOrderByPrecoMensalAsc();

    @EntityGraph(attributePaths = "servicos")
    Optional<Plano> findWithServicosByCodigo(String codigo);
}
