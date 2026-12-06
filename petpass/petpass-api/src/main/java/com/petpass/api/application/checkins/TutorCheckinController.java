package com.petpass.api.application.checkins;

import com.petpass.api.application.atendimentos.ConsumoTutorDTO;
import com.petpass.api.application.comum.Pagina;
import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.service.AtendimentoService;
import com.petpass.api.domain.service.CheckinService;
import com.petpass.api.domain.util.TentativasLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;

@RestController
@RequestMapping("/v1/tutor")
@RequiredArgsConstructor
public class TutorCheckinController {

    private final CheckinService checkins;
    private final AtendimentoService atendimentos;
    private final UsuarioAtual usuarios;
    private final TentativasLimiter resgateLimiter;

    /** Resgata um check-in por código de 5 dígitos ou token do QR. */
    @PostMapping("/check-ins/resgatar")
    public ResgateDTO resgatar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ResgatarRequest req) {
        var tutor = usuarios.exigirTutor(jwt);
        if (!resgateLimiter.permitir("resgate:" + tutor.getId())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, CodigoErro.RATE_LIMITED,
                    "Muitas tentativas. Aguarde um minuto e tente de novo");
        }
        boolean temCodigo = req.codigo() != null && !req.codigo().isBlank();
        boolean temToken = req.token() != null && !req.token().isBlank();
        if (temCodigo == temToken) {
            throw new ApiException(HttpStatus.BAD_REQUEST, CodigoErro.INVALID_REQUEST,
                    "Envie o código de 5 dígitos ou o token do QR");
        }
        return ResgateDTO.de(checkins.resgatar(tutor.getId(), temCodigo ? req.codigo() : req.token()));
    }

    /** Histórico de consumos do tutor. mes no formato 2026-11 (padrão: mês atual). */
    @GetMapping("/consumos")
    public Pagina<ConsumoTutorDTO> consumos(@AuthenticationPrincipal Jwt jwt,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        var tutor = usuarios.exigirTutor(jwt);
        return atendimentos.historico(tutor.getId(), mes, page, size).mapear(ConsumoTutorDTO::de);
    }
}
