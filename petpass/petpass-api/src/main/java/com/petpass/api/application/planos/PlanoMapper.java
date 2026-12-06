package com.petpass.api.application.planos;

import com.petpass.api.domain.entity.Plano;
import com.petpass.api.domain.entity.Servico;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class PlanoMapper {

    // Mesma ordem em que os serviços aparecem no desenho do portal.
    private static final List<String> ORDEM =
            List.of("BANHO", "TOSA_HIGIENICA", "TOSA_GERAL", "TOSA_ESTILIZADA");

    public PlanoDTO toDTO(Plano p) {
        List<PlanoDTO.ServicoDTO> servicos = p.getServicos().stream()
                .sorted(Comparator.comparingInt((Servico s) -> {
                    int i = ORDEM.indexOf(s.getCodigo());
                    return i < 0 ? Integer.MAX_VALUE : i;
                }).thenComparing(Servico::getNome))
                .map(s -> new PlanoDTO.ServicoDTO(s.getCodigo(), s.getNome()))
                .toList();

        return PlanoDTO.builder()
                .codigo(p.getCodigo())
                .nome(p.getNome())
                .precoMensal(p.getPrecoMensal())
                .vouchersMes(p.getVouchersMes())
                .descontoPct(p.getDescontoPct())
                .servicos(servicos)
                .build();
    }
}
