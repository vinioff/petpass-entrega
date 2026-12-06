package com.petpass.api.application.planos;

import com.petpass.api.domain.entity.Plano;
import com.petpass.api.domain.service.PlanoService;
import com.petpass.api.infra.repository.PlanoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlanoServiceImpl implements PlanoService {

    private final PlanoRepository repository;

    @Override
    public List<Plano> listAll() {
        return repository.findAllByOrderByPrecoMensalAsc();
    }

    @Override
    public Optional<Plano> getByCodigo(String codigo) {
        return repository.findWithServicosByCodigo(codigo);
    }
}
