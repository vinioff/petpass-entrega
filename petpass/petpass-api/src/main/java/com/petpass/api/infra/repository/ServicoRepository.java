package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.Servico;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicoRepository extends JpaRepository<Servico, String> {
}
