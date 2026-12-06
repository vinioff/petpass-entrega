package com.petpass.api.application.assinaturas;

import com.petpass.api.application.comum.Pagina;
import com.petpass.api.application.estabelecimento.LojaAtual;
import com.petpass.api.application.usuarios.UsuarioAtual;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
public class AdesaoLojaController {
    private final UsuarioAtual usuarios;
    private final LojaAtual lojas;
    private final AdesoesLoja adesoes;

    @GetMapping("/tutor/adesoes/lojas")
    public Pagina<AdesoesLoja.Unidade> lojas(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        usuarios.exigirTutor(jwt);
        return adesoes.lojas(page, size);
    }

    @PostMapping("/tutor/adesoes")
    public ResponseEntity<AssinaturaDTO> solicitar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Solicitar req) {
        var pedido = adesoes.solicitar(usuarios.exigirTutor(jwt).getId(), req.planoCodigo(), req.lojaId());
        return ResponseEntity.status(pedido.criado() ? HttpStatus.CREATED : HttpStatus.OK).body(pedido.adesao());
    }

    @GetMapping("/estabelecimento/adesoes")
    public Pagina<AdesoesLoja.Solicitacao> listar(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return adesoes.listar(lojas.exigir(jwt).getId(), page, size);
    }

    @PostMapping("/estabelecimento/adesoes/{id}/ativar")
    public AssinaturaDTO ativar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return adesoes.ativar(lojas.exigir(jwt), id);
    }

    public record Solicitar(@NotBlank @Size(max = 20) String planoCodigo, @NotNull UUID lojaId) {}
}
