package com.petpass.api.application.parceiros;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class EstabelecimentoDTO {
    private UUID id;
    private String nome;
    private String categoria;
    private String endereco;
    private String telefone;
    private Double latitude;
    private Double longitude;
    /** Caminho relativo (ex.: /v1/imagens/{id}); null se a loja ainda não enviou imagem. */
    private String logoUrl;
    private String capaUrl;
}
