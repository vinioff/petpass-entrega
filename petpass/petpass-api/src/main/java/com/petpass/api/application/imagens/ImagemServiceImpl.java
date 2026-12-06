package com.petpass.api.application.imagens;

import com.petpass.api.domain.entity.Imagem;
import com.petpass.api.domain.enums.ImageExtension;
import com.petpass.api.domain.service.ImagemService;
import com.petpass.api.infra.repository.ImagemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ImagemServiceImpl implements ImagemService {

    private final ImagemRepository repository;
    private final ValidacaoImagem validacao;

    @Override
    @Transactional
    public Imagem salvar(byte[] bytes) {
        // O formato vem dos bytes do arquivo, não do Content-Type enviado pelo cliente (que pode ser falsificado).
        ImageExtension formato = validacao.validar(bytes);

        Imagem imagem = new Imagem();
        imagem.setContentType(formato.getMediaType().toString());
        imagem.setTamanho(bytes.length);
        imagem.setConteudo(bytes);
        return repository.save(imagem);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Imagem> buscar(UUID id) {
        return repository.findById(id);
    }

    @Override
    @Transactional
    public void remover(UUID id) {
        repository.deleteById(id);
    }
}
