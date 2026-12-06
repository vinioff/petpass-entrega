package com.petpass.api.application.usuarios;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.service.UsuarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@RestController
@RequestMapping("/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final UsuarioService service;

    // GET /v1/me : 404 se a conta do Firebase ainda não tem cadastro no Pet Pass
    @GetMapping
    public UsuarioDTO me(@AuthenticationPrincipal Jwt jwt) {
        return service.buscarPorAuthUid(jwt.getSubject())
                .map(this::toDTO)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cadastro não concluído"));
    }

    // POST /v1/me : primeiro acesso. Se já existir, devolve o cadastro atual sem alterar o papel.
    @PostMapping
    public ResponseEntity<UsuarioDTO> criar(@AuthenticationPrincipal Jwt jwt,
                                            @Valid @RequestBody CriarUsuarioRequest req) {
        Privacidade.validarVersao(req.termosVersao());
        Optional<Usuario> existente = service.buscarPorAuthUid(jwt.getSubject());
        if (existente.isPresent()) {
            return ResponseEntity.ok(toDTO(existente.get()));
        }
        Usuario novo = service.criar(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsString("name"), req.papel(), req.nome());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDTO(novo));
    }

    private UsuarioDTO toDTO(Usuario u) {
        return new UsuarioDTO(u.getId(), u.getNome(), u.getEmail(), u.getPapel(), u.getStatus(), u.getTermosVersao(), Privacidade.VERSAO);
    }
}
