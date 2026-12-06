package com.petpass.api.application.planos;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class PlanoDTO {

    private String codigo;
    private String nome;
    private BigDecimal precoMensal;
    private int vouchersMes;
    private int descontoPct;
    private List<ServicoDTO> servicos;

    public record ServicoDTO(String codigo, String nome) {}
}
