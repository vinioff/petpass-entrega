package com.petpass.api.application.atendimentos;

import com.petpass.api.application.comum.Pagina;
import com.petpass.api.application.estabelecimento.LojaAtual;
import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.service.AtendimentoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/v1/estabelecimento/atendimentos")
@RequiredArgsConstructor
public class EstabelecimentoAtendimentosController {

    private final AtendimentoService atendimentos;
    private final LojaAtual lojaAtual;
    private final UsuarioAtual usuarios;

    /** Filtros opcionais: de e ate (AAAA-MM-DD, inclusivos), servico (código), page (de 0) e size (máx. 50). */
    @GetMapping
    public Pagina<AtendimentoDTO> listar(@AuthenticationPrincipal Jwt jwt,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                         @RequestParam(required = false) String servico,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        var loja = lojaAtual.exigir(jwt);
        return atendimentos.listar(loja.getId(), de, ate, servico, page, size).mapear(AtendimentoDTO::de);
    }

    /** Cancela com motivo e devolve a cota ao tutor. */
    @PostMapping("/{id}/cancelar")
    public CancelamentoDTO cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                    @Valid @RequestBody CancelarAtendimentoRequest req) {
        var loja = lojaAtual.exigir(jwt);
        var lojista = usuarios.exigirLojista(jwt);
        return CancelamentoDTO.de(atendimentos.cancelar(loja.getId(), id, lojista.getId(), req.motivo()));
    }
}
