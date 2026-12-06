package com.petpass.api.application.estabelecimento;

import com.petpass.api.application.parceiros.EstabelecimentoMapper;
import com.petpass.api.application.usuarios.UsuarioAtual;
import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.TipoImagemLoja;
import com.petpass.api.domain.service.EstabelecimentoService;
import com.petpass.api.domain.util.Cnpj;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

/** A loja do lojista logado. O id da loja nunca vem do cliente: sai do usuário do token. */
@RestController
@RequestMapping("/v1/estabelecimento")
@RequiredArgsConstructor
public class EstabelecimentoController {

    private final EstabelecimentoService service;
    private final EstabelecimentoMapper mapper;
    private final UsuarioAtual atual;

    private final com.petpass.api.infra.repository.EstabelecimentoRepository lojas;

    @PostMapping("/reenviar")
    @org.springframework.transaction.annotation.Transactional
    public MinhaLojaDTO reenviar(@AuthenticationPrincipal Jwt jwt) {
        var loja = lojas.findWithLockById(lojaDe(atual.exigirLojista(jwt)).getId()).orElseThrow();
        if (loja.getAtivo() || loja.getDecisaoMotivo() == null)
            throw new com.petpass.api.domain.exception.ApiException(HttpStatus.CONFLICT,
                    com.petpass.api.domain.exception.CodigoErro.INVALID_REQUEST, "Somente lojas recusadas podem reenviar");
        loja.setDecisaoEm(null);
        loja.setDecisaoPor(null);
        loja.setDecisaoMotivo(null);
        return mapper.toMinhaLoja(loja);
    }

    // GET /v1/estabelecimento
    @GetMapping
    public MinhaLojaDTO minha(@AuthenticationPrincipal Jwt jwt) {
        return mapper.toMinhaLoja(lojaDe(atual.exigirLojista(jwt)));
    }

    // POST /v1/estabelecimento : cadastro da loja (nasce pendente de credenciamento)
    @PostMapping
    public ResponseEntity<MinhaLojaDTO> criar(@AuthenticationPrincipal Jwt jwt,
                                              @Valid @RequestBody CriarEstabelecimentoRequest req) {
        Usuario lojista = atual.exigirLojista(jwt);
        if (!Cnpj.valido(req.cnpj())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ inválido");
        }
        Estabelecimento loja = service.criar(lojista.getId(), req.nome().trim(), Cnpj.normalizar(req.cnpj()),
                req.categoria(), req.endereco(), req.telefone(), req.dados());
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toMinhaLoja(loja));
    }

    @PutMapping
    public MinhaLojaDTO atualizar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DadosLoja dados) {
        var loja = lojaDe(atual.exigirLojista(jwt));
        return mapper.toMinhaLoja(service.atualizarDados(loja.getId(), dados));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/{tipo:logo|capa}")
    public MinhaLojaDTO remover(@AuthenticationPrincipal Jwt jwt,
            @org.springframework.web.bind.annotation.PathVariable String tipo) {
        var loja = lojaDe(atual.exigirLojista(jwt));
        return mapper.toMinhaLoja(service.removerImagem(loja.getId(),
                "logo".equals(tipo) ? TipoImagemLoja.LOGO : TipoImagemLoja.CAPA));
    }

    // PUT /v1/estabelecimento/logo   (multipart, campo "arquivo")
    @PutMapping(value = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MinhaLojaDTO logo(@AuthenticationPrincipal Jwt jwt,
                             @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return trocarImagem(jwt, TipoImagemLoja.LOGO, arquivo);
    }

    // PUT /v1/estabelecimento/capa   (multipart, campo "arquivo")
    @PutMapping(value = "/capa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MinhaLojaDTO capa(@AuthenticationPrincipal Jwt jwt,
                             @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return trocarImagem(jwt, TipoImagemLoja.CAPA, arquivo);
    }

    private MinhaLojaDTO trocarImagem(Jwt jwt, TipoImagemLoja tipo, MultipartFile arquivo) throws IOException {
        Estabelecimento loja = lojaDe(atual.exigirLojista(jwt));
        return mapper.toMinhaLoja(service.atualizarImagem(loja.getId(), tipo, arquivo.getBytes()));
    }

    private Estabelecimento lojaDe(Usuario lojista) {
        return service.buscarPorProprietario(lojista.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Loja ainda não cadastrada"));
    }
}
