package com.petpass.api.application.usuarios;

import com.petpass.api.application.imagens.ValidacaoImagem;
import com.petpass.api.infra.repository.UsuarioRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/v1/tutor")
@RequiredArgsConstructor
public class PerfilTutor {
    private static final String CAMPOS_PET = """
            id, nome, especie, raca, nascimento, peso_kg,
            EXISTS (SELECT 1 FROM pet_fotos WHERE pet_id=pets.id) AS tem_foto
            """;
    private final UsuarioAtual atual;
    private final UsuarioRepository usuarios;
    private final JdbcClient db;
    private final ValidacaoImagem validacaoImagem;

    @GetMapping("/perfil")
    public Dados consultar(@AuthenticationPrincipal Jwt jwt) {
        var tutor = atual.exigirTutor(jwt);
        return new Dados(tutor.getNome(), tutor.getTelefone(), tutor.getUf(), tutor.getCidade(), tutor.getMunicipioIbge());
    }

    @PutMapping("/perfil")
    @Transactional
    public Dados alterar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Dados dados) {
        var tutor = usuarios.findWithLockById(atual.exigirTutor(jwt).getId()).orElseThrow();
        tutor.setNome(dados.nome().trim());
        tutor.setTelefone(dados.telefone());
        tutor.setUf(dados.uf());
        tutor.setCidade(dados.cidade());
        tutor.setMunicipioIbge(dados.municipioIbge());
        return consultar(jwt);
    }

    @GetMapping("/pets")
    public List<Pet> listar(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("SELECT " + CAMPOS_PET + " FROM pets WHERE usuario_id=:dono ORDER BY nome,id")
                .param("dono", atual.exigirTutor(jwt).getId()).query(Pet.class).list();
    }

    @PostMapping("/pets")
    @ResponseStatus(HttpStatus.CREATED)
    public Pet criar(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PetDados p) {
        return parametros("INSERT INTO pets(usuario_id,nome,especie,raca,nascimento,peso_kg) "
                + "VALUES (:dono,:nome,:especie,:raca,:nascimento,:peso) RETURNING " + CAMPOS_PET, jwt, p)
                .query(Pet.class).single();
    }

    @PutMapping("/pets/{id}")
    public Pet alterarPet(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PetDados p) {
        return parametros("UPDATE pets SET nome=:nome,especie=:especie,raca=:raca,nascimento=:nascimento,peso_kg=:peso "
                + "WHERE id=:id AND usuario_id=:dono RETURNING " + CAMPOS_PET, jwt, p)
                .param("id", id).query(Pet.class).optional().orElseThrow(PerfilTutor::naoEncontrado);
    }

    @DeleteMapping("/pets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("DELETE FROM pets WHERE id=:id AND usuario_id=:dono")
                .param("id",id).param("dono",atual.exigirTutor(jwt).getId()).update() == 0) throw naoEncontrado();
    }

    @GetMapping("/pets/{id}/foto")
    public ResponseEntity<byte[]> foto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        var foto = db.sql("""
                SELECT content_type, conteudo FROM pet_fotos JOIN pets ON pets.id=pet_fotos.pet_id
                WHERE pets.id=:id AND usuario_id=:dono
                """).param("id", id).param("dono", atual.exigirTutor(jwt).getId())
                .query((rs, linha) -> new Foto(rs.getString("content_type"), rs.getBytes("conteudo")))
                .optional().orElseThrow(PerfilTutor::naoEncontrado);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(foto.contentType()))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .body(foto.conteudo());
    }

    @PutMapping(value = "/pets/{id}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void salvarFoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                           @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        bloquearPetDoTutor(jwt, id);
        byte[] conteudo = arquivo.getBytes();
        var formato = validacaoImagem.validarFoto(conteudo);
        db.sql("""
                INSERT INTO pet_fotos(pet_id, content_type, conteudo) VALUES (:id, :tipo, :conteudo)
                ON CONFLICT (pet_id) DO UPDATE
                SET content_type=excluded.content_type, conteudo=excluded.conteudo
                """).param("id", id).param("tipo", formato.getMediaType().toString())
                .param("conteudo", conteudo).update();
    }

    @DeleteMapping("/pets/{id}/foto")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void removerFoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        bloquearPetDoTutor(jwt, id);
        db.sql("DELETE FROM pet_fotos WHERE pet_id=:id").param("id", id).update();
    }

    private void bloquearPetDoTutor(Jwt jwt, UUID id) {
        db.sql("SELECT id FROM pets WHERE id=:id AND usuario_id=:dono FOR UPDATE")
                .param("id", id).param("dono", atual.exigirTutor(jwt).getId())
                .query(UUID.class).optional().orElseThrow(PerfilTutor::naoEncontrado);
    }

    private JdbcClient.StatementSpec parametros(String sql, Jwt jwt, PetDados p) {
        return db.sql(sql).param("dono", atual.exigirTutor(jwt).getId())
                .param("nome",p.nome().trim()).param("especie",p.especie().trim())
                .param("raca",p.raca()).param("nascimento",p.nascimento()).param("peso",p.pesoKg());
    }

    private static ResponseStatusException naoEncontrado() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Pet não encontrado");
    }

    public record Dados(@NotBlank @Size(max=120) String nome,
                        @Pattern(regexp="[+0-9 ().-]{7,20}") String telefone,
                        @Pattern(regexp="AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO") String uf,
                        @Size(max=120) String cidade, @Min(1000000) @Max(9999999) Integer municipioIbge) {
        @AssertTrue
        public boolean isLocalidadeValida() {
            return municipioIbge == null || (uf != null && cidade != null && !cidade.isBlank());
        }
    }
    private record Foto(String contentType, byte[] conteudo) {}
    public record Pet(UUID id, String nome, String especie, String raca, LocalDate nascimento,
                      BigDecimal pesoKg, boolean temFoto) {}
    public record PetDados(@NotBlank @Size(max=80) String nome, @NotBlank @Size(max=20) String especie,
                           @Size(max=60) String raca, @PastOrPresent LocalDate nascimento,
                           @Positive BigDecimal pesoKg) {}
}
