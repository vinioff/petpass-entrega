package com.petpass.api.application.estabelecimento;

import com.petpass.api.domain.entity.Estabelecimento;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record DadosLoja(
        @Pattern(regexp="AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO") String uf,
        @Min(1000000) @Max(9999999) Integer municipioIbge,
        @Size(max=120) String cidade,
        @Pattern(regexp="[0-9]{8}") String cep,
        @Size(max=120) String bairro,
        @Size(max=255) String endereco,
        @Pattern(regexp="[+0-9 ().-]{7,20}") String telefone,
        @Size(max=350) String descricao,
        @Size(max=200) String horario,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude) {

    @AssertTrue(message="Informe latitude e longitude juntas e associe o código IBGE a um estado e uma cidade")
    public boolean isLocalizacaoValida() {
        return (latitude == null) == (longitude == null)
                && (municipioIbge == null || (uf != null && cidade != null && !cidade.isBlank()));
    }

    public void aplicar(Estabelecimento loja) {
        loja.setUf(uf);
        loja.setMunicipioIbge(municipioIbge);
        loja.setCidade(cidade);
        loja.setCep(cep);
        loja.setBairro(bairro);
        loja.setEndereco(endereco);
        loja.setTelefone(telefone);
        loja.setDescricao(descricao);
        loja.setHorario(horario);
        loja.setLatitude(latitude == null ? null : latitude.doubleValue());
        loja.setLongitude(longitude == null ? null : longitude.doubleValue());
    }

    public static DadosLoja de(Estabelecimento loja) {
        return new DadosLoja(loja.getUf(), loja.getMunicipioIbge(), loja.getCidade(), loja.getCep(),
                loja.getBairro(), loja.getEndereco(), loja.getTelefone(), loja.getDescricao(), loja.getHorario(),
                loja.getLatitude() == null ? null : BigDecimal.valueOf(loja.getLatitude()),
                loja.getLongitude() == null ? null : BigDecimal.valueOf(loja.getLongitude()));
    }
}
