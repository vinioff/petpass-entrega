package com.petpass.api.application.checkins;

import com.petpass.api.application.estabelecimento.LojaAtual;
import com.petpass.api.domain.service.CheckinService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.util.UUID;

@RestController
@RequestMapping("/v1/estabelecimento/check-ins")
@RequiredArgsConstructor
public class EstabelecimentoCheckinController {

    private final CheckinService checkins;
    private final LojaAtual lojaAtual;
    private final Clock clock;

    /** Gera QR + código de 5 dígitos (vale 2 minutos). */
    @PostMapping
    public ResponseEntity<CheckinDTO> gerar(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody GerarCheckinRequest req) {
        var loja = lojaAtual.exigir(jwt);
        var gerada = checkins.gerar(loja.getId(), req.servico());
        return ResponseEntity.status(HttpStatus.CREATED).body(CheckinDTO.nova(gerada, clock.instant()));
    }

    /** O portal consulta de tempos em tempos para saber se o tutor já leu. */
    @GetMapping("/{id}")
    public CheckinDTO status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        var loja = lojaAtual.exigir(jwt);
        return CheckinDTO.de(checkins.detalhar(loja.getId(), id), clock.instant());
    }

    @PostMapping("/{id}/cancelar")
    public CheckinDTO cancelar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        var loja = lojaAtual.exigir(jwt);
        return CheckinDTO.cancelada(checkins.cancelar(loja.getId(), id));
    }
}
