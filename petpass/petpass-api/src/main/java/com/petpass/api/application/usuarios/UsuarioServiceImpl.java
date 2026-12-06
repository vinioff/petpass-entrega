package com.petpass.api.application.usuarios;

import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.domain.service.UsuarioService;
import com.petpass.api.infra.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UsuarioServiceImpl implements UsuarioService {

    private final UsuarioRepository repository;

    @Override
    public Optional<Usuario> buscarPorAuthUid(String authUid) {
        return repository.findByAuthUid(authUid);
    }

    @Override
    public Optional<Usuario> buscarPorId(UUID id) {
        return repository.findById(id);
    }

    @Override
    @Transactional
    public Usuario criar(String authUid, String email, String nomeDoToken, Papel papel, String nomeInformado) {
        if (!StringUtils.hasText(email)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A conta não tem e-mail");
        }
        String emailNormalizado = email.trim().toLowerCase();
        if (repository.existsByEmail(emailNormalizado)) {
            throw new com.petpass.api.domain.exception.ApiException(HttpStatus.CONFLICT,
                    com.petpass.api.domain.exception.CodigoErro.ACCOUNT_CONFLICT,"Este e-mail já pertence a outra conta");
        }

        Usuario usuario = Usuario.builder()
                .authUid(authUid)
                .email(emailNormalizado)
                .nome(escolherNome(nomeInformado, nomeDoToken, emailNormalizado))
                .papel(papel)
                // O cliente só escolhe o tipo de conta; a API decide o status.
                .status(papel == Papel.LOJISTA ? StatusUsuario.PENDENTE : StatusUsuario.ATIVO)
                .termosVersao(Privacidade.VERSAO)
                .lgpdAceiteEm(LocalDateTime.now())
                .build();
        try {
            return repository.saveAndFlush(usuario);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new com.petpass.api.domain.exception.ApiException(HttpStatus.CONFLICT,
                    com.petpass.api.domain.exception.CodigoErro.ACCOUNT_CONFLICT, "Conta já cadastrada");
        }
    }

    private String escolherNome(String informado, String doToken, String email) {
        String nome = StringUtils.hasText(informado) ? informado
                : StringUtils.hasText(doToken) ? doToken
                : email.substring(0, email.indexOf('@') > 0 ? email.indexOf('@') : email.length());
        nome = nome.trim();
        return nome.length() > 120 ? nome.substring(0, 120) : nome;
    }
}
