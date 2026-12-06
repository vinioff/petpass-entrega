package com.petpass.api.application.parceiros;

import com.petpass.api.application.estabelecimento.MinhaLojaDTO;
import com.petpass.api.domain.entity.Estabelecimento;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class EstabelecimentoMapper {

    public EstabelecimentoDTO toDTO(Estabelecimento e) {
        return EstabelecimentoDTO.builder()
                .id(e.getId())
                .nome(e.getNome())
                .categoria(e.getCategoria().name())
                .endereco(e.getEndereco())
                .telefone(e.getTelefone())
                .latitude(e.getLatitude())
                .longitude(e.getLongitude())
                .logoUrl(urlImagem(e.getLogoImagemId()))
                .capaUrl(urlImagem(e.getCapaImagemId()))
                .build();
    }

    public MinhaLojaDTO toMinhaLoja(Estabelecimento e) {
        return new MinhaLojaDTO(e.getId(), e.getNome(), e.getCategoria().name(), e.getCnpj(), e.getEndereco(),
                e.getTelefone(), Boolean.TRUE.equals(e.getAtivo()),
                urlImagem(e.getLogoImagemId()), urlImagem(e.getCapaImagemId()), e.credenciamento(),
                e.getDecisaoMotivo(), e.getDecisaoPor(), e.getDecisaoEm(),
                com.petpass.api.application.estabelecimento.DadosLoja.de(e));
    }

    private String urlImagem(UUID imagemId) {
        return imagemId == null ? null : "/v1/imagens/" + imagemId;
    }
}
