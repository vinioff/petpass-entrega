package com.petpass.api.application.assinaturas;

import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.domain.service.AssinaturaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/tutor")
@RequiredArgsConstructor
public class TutorAssinaturaController {

    private final AssinaturaService assinaturas;
    private final UsuarioAtual usuarios;

    private final Pagamentos pagamentos;
    private final AdesoesLoja adesoes;

    @RequestMapping(value="/pagamentos", method={RequestMethod.GET, RequestMethod.POST})
    public java.util.List<Pagamentos.Cobranca> cobrancas(@AuthenticationPrincipal Jwt jwt) {
        return pagamentos.listar(usuarios.exigirTutor(jwt).getId());
    }

    @PostMapping("/pagamentos/{id}/simular")
    public java.util.Map<String,Boolean> pagar(@AuthenticationPrincipal Jwt jwt, @PathVariable java.util.UUID id) {
        pagamentos.simular(usuarios.exigirTutor(jwt).getId(),id);
        return java.util.Map.of("pago",true);
    }

    /** Contrata um plano (pagamento simulado no MVP). */
    @PostMapping("/assinaturas")
    public ResponseEntity<AssinaturaDTO> contratar(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody ContratarRequest req) {
        var tutor = usuarios.exigirTutor(jwt);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(AssinaturaDTO.de(assinaturas.contratar(tutor.getId(), req.planoCodigo())));
    }

    @PutMapping("/assinatura")
    public AssinaturaDTO mudar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ContratarRequest req) {
        return AssinaturaDTO.de(assinaturas.mudar(usuarios.exigirTutor(jwt).getId(), req.planoCodigo()));
    }

    @GetMapping("/assinatura")
    public AssinaturaDTO atual(@AuthenticationPrincipal Jwt jwt) {
        var tutor = usuarios.exigirTutor(jwt);
        return assinaturas.atual(tutor.getId())
                .map(adesoes::detalhar)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.SUBSCRIPTION_REQUIRED,
                        "Você não tem assinatura ativa"));
    }

    @PostMapping("/assinatura/cancelar")
    public AssinaturaDTO cancelar(@AuthenticationPrincipal Jwt jwt) {
        var tutor = usuarios.exigirTutor(jwt);
        return AssinaturaDTO.de(assinaturas.cancelar(tutor.getId()));
    }

    @GetMapping("/cotas")
    public CotasDTO cotas(@AuthenticationPrincipal Jwt jwt) {
        var tutor = usuarios.exigirTutor(jwt);
        return CotasDTO.de(assinaturas.cotas(tutor.getId()));
    }
}
