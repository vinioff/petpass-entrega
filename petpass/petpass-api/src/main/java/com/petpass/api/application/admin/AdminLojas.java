package com.petpass.api.application.admin;

import com.petpass.api.application.estabelecimento.MinhaLojaDTO;
import com.petpass.api.application.parceiros.EstabelecimentoMapper;
import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.infra.repository.EstabelecimentoRepository;
import com.petpass.api.infra.repository.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;

@RestController
@RequestMapping("/v1/admin/lojas")
@RequiredArgsConstructor
public class AdminLojas {
    private final UsuarioAtual atual;
    private final UsuarioRepository usuarios;
    private final EstabelecimentoRepository lojas;
    private final EstabelecimentoMapper mapper;
    private final Clock clock;

    @GetMapping
    @Transactional(readOnly=true)
    public List<MinhaLojaDTO> pendentes(@AuthenticationPrincipal Jwt jwt) {
        atual.exigirAdmin(jwt);
        return lojas.findTop100ByAtivoFalseAndDecisaoEmIsNullOrderByCriadoEmAsc()
                .stream().map(mapper::toMinhaLoja).toList();
    }

    @PostMapping("/{id}/aprovar")
    @Transactional
    public MinhaLojaDTO aprovar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return decidir(jwt, id, null);
    }

    @PostMapping("/{id}/recusar")
    @Transactional
    public MinhaLojaDTO recusar(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Recusa recusa) {
        return decidir(jwt, id, recusa.motivo().trim());
    }

    private MinhaLojaDTO decidir(Jwt jwt, UUID id, String motivo) {
        var admin = atual.exigirAdmin(jwt);
        var loja = lojas.findWithLockById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.MERCHANT_NOT_FOUND, "Loja não encontrada"));
        if (loja.getAtivo() || loja.getDecisaoEm() != null || loja.getProprietarioId() == null) {
            throw new ApiException(HttpStatus.CONFLICT, CodigoErro.MERCHANT_ALREADY_REVIEWED, "Loja já avaliada ou sem proprietário");
        }
        var dono = usuarios.findWithLockById(loja.getProprietarioId()).orElseThrow();
        loja.setAtivo(motivo == null);
        loja.setDecisaoMotivo(motivo);
        loja.setDecisaoPor(admin.getId());
        loja.setDecisaoEm(clock.instant());
        dono.setStatus(motivo == null ? StatusUsuario.ATIVO : StatusUsuario.PENDENTE);
        return mapper.toMinhaLoja(loja);
    }

    public record Recusa(@NotBlank @Size(max=300) String motivo) {}
}
