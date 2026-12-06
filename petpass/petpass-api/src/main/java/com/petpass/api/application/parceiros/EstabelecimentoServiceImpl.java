package com.petpass.api.application.parceiros;

import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.entity.Imagem;
import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import com.petpass.api.domain.enums.TipoImagemLoja;
import com.petpass.api.domain.service.EstabelecimentoService;
import com.petpass.api.domain.service.ImagemService;
import com.petpass.api.infra.repository.EstabelecimentoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EstabelecimentoServiceImpl implements EstabelecimentoService {

    private final EstabelecimentoRepository repository;
    private final ImagemService imagemService;

    @Override
    public Optional<Estabelecimento> getById(UUID id) {
        return repository.findById(id).filter(Estabelecimento::getAtivo);
    }

    @Override
    public List<Estabelecimento> search(CategoriaEstabelecimento categoria, String query) {
        return repository.buscar(categoria, query);
    }

    @Override
    public List<Estabelecimento> nearby(double latitude, double longitude, double raioKm) {
        return repository.buscarProximos(latitude, longitude, raioKm * 1000);
    }

    @Override
    public Optional<Estabelecimento> buscarPorProprietario(UUID proprietarioId) {
        return repository.findByProprietarioId(proprietarioId);
    }

    @Override
    @Transactional
    public Estabelecimento criar(UUID proprietarioId, String nome, String cnpj, CategoriaEstabelecimento categoria,
                                 String endereco, String telefone, com.petpass.api.application.estabelecimento.DadosLoja dados) {
        if (repository.findByProprietarioId(proprietarioId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já cadastrou uma loja");
        }
        if (repository.existsByCnpj(cnpj)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este CNPJ já está cadastrado");
        }
        Estabelecimento loja = Estabelecimento.builder()
                .proprietarioId(proprietarioId)
                .nome(nome)
                .cnpj(cnpj)
                .categoria(categoria)
                .endereco(endereco)
                .telefone(telefone)
                .ativo(false)               // só entra na rede depois do credenciamento
                .build();
        if (dados != null) dados.aplicar(loja);
        try {
            return repository.saveAndFlush(loja);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Loja ou CNPJ já cadastrado");
        }
    }

    @Override
    @Transactional
    public Estabelecimento atualizarDados(UUID id, com.petpass.api.application.estabelecimento.DadosLoja dados) {
        Estabelecimento loja = repository.findWithLockById(id).orElseThrow();
        dados.aplicar(loja);
        return loja;
    }

    @Override
    @Transactional
    public Estabelecimento removerImagem(UUID id, TipoImagemLoja tipo) {
        return gravarImagem(id, tipo, null);
    }

    @Override
    @Transactional
    public Estabelecimento atualizarImagem(UUID id, TipoImagemLoja tipo, byte[] bytes) {
        return gravarImagem(id, tipo, imagemService.salvar(bytes));
    }

    private Estabelecimento gravarImagem(UUID id, TipoImagemLoja tipo, Imagem nova) {
        // O id vem sempre da loja do lojista logado (nunca do cliente), então a loja pendente também pode se personalizar.
        Estabelecimento loja = repository.findWithLockById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Loja não encontrada"));

        UUID antiga;
        if (tipo == TipoImagemLoja.LOGO) {
            antiga = loja.getLogoImagemId();
            loja.setLogoImagemId(nova == null ? null : nova.getId());
        } else {
            antiga = loja.getCapaImagemId();
            loja.setCapaImagemId(nova == null ? null : nova.getId());
        }
        repository.saveAndFlush(loja);

        if (antiga != null) {
            imagemService.remover(antiga);
        }
        return loja;
    }
}
