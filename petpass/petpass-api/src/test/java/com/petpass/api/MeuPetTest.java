package com.petpass.api;

import com.jayway.jsonpath.JsonPath;
import com.petpass.api.application.usuarios.Privacidade;
import com.petpass.api.domain.entity.Usuario;
import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
import com.petpass.api.infra.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MeuPetTest {
    private static final String PETS = "/v1/tutor/pets";
    @Autowired MockMvc mvc;
    @Autowired UsuarioRepository usuarios;
    @Autowired JdbcClient db;
    @Autowired Privacidade privacidade;
    @MockitoBean(name = "jwtDecoder") JwtDecoder decoder;

    @Test
    void gravaPesoNumericoEPodeLimparNaEdicao() throws Exception {
        String tutor = tutor();
        String pet = criar(tutor, ",\"pesoKg\":4.5");
        mvc.perform(get(PETS).header("Authorization", tutor))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].pesoKg").value(4.5));
        mvc.perform(put(pet).header("Authorization", tutor).contentType(APPLICATION_JSON)
                        .content(petJson(",\"pesoKg\":null")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pesoKg").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-4.5"})
    void rejeitaPesoInvalido(String peso) throws Exception {
        mvc.perform(post(PETS).header("Authorization", tutor()).contentType(APPLICATION_JSON)
                        .content(petJson(",\"pesoKg\":" + peso)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fotoValidaPodeSerTrocadaERemovidaApenasPeloDono() throws Exception {
        String dono = tutor();
        String outro = tutor();
        String pet = criar(dono, "");
        byte[] primeira = imagem("png");
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(primeira)).header("Authorization", dono))
                .andExpect(status().isNoContent());
        mvc.perform(get(PETS).header("Authorization", dono))
                .andExpect(jsonPath("$[0].temFoto").value(true));
        mvc.perform(get(pet + "/foto").header("Authorization", dono))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(primeira));
        mvc.perform(get(pet + "/foto").header("Authorization", outro)).andExpect(status().isNotFound());
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(primeira)).header("Authorization", outro))
                .andExpect(status().isNotFound());
        mvc.perform(delete(pet + "/foto").header("Authorization", outro)).andExpect(status().isNotFound());

        byte[] segunda = imagem("jpeg");
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(segunda)).header("Authorization", dono))
                .andExpect(status().isNoContent());
        mvc.perform(get(pet + "/foto").header("Authorization", dono))
                .andExpect(content().contentType("image/jpeg")).andExpect(content().bytes(segunda));
        mvc.perform(delete(pet + "/foto").header("Authorization", dono)).andExpect(status().isNoContent());
        mvc.perform(get(pet + "/foto").header("Authorization", dono)).andExpect(status().isNotFound());
        mvc.perform(get(PETS).header("Authorization", dono)).andExpect(jsonPath("$[0].temFoto").value(false));
    }

    @Test
    void rejeitaArquivoFalsoTruncadoOuGrandeEPreservaFotoAnterior() throws Exception {
        String dono = tutor();
        String pet = criar(dono, "");
        byte[] png = imagem("png");
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo("texto".getBytes())).header("Authorization", dono))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(png)).header("Authorization", dono))
                .andExpect(status().isNoContent());
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(java.util.Arrays.copyOf(png, 10))).header("Authorization", dono))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(new byte[2 * 1024 * 1024 + 1])).header("Authorization", dono))
                .andExpect(status().is(413));
        mvc.perform(get(pet + "/foto").header("Authorization", dono)).andExpect(content().bytes(png));
    }

    @Test
    void exportaPesoEFotoEExclusaoDaContaRemoveOArquivo() throws Exception {
        var builder = RestClient.builder().baseUrl("http://chat.test");
        var chat = MockRestServiceServer.bindTo(builder).build();
        chat.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("http://chat.test/interno/dados"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("{}", APPLICATION_JSON));
        chat.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("http://chat.test/interno/encerrar"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent());
        Object original = ReflectionTestUtils.getField(privacidade, "chat");
        ReflectionTestUtils.setField(privacidade, "chat", builder.build());
        try {
            String dono = tutor();
            String pet = criar(dono, ",\"pesoKg\":4.5");
            byte[] png = imagem("png");
            mvc.perform(multipart(PUT, pet + "/foto").file(arquivo(png)).header("Authorization", dono))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/v1/me/dados").header("Authorization", dono))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pets[0].peso_kg").value(4.5))
                    .andExpect(jsonPath("$.pets[0].foto_tipo").value("image/png"))
                    .andExpect(jsonPath("$.pets[0].foto_conteudo").value(Base64.getEncoder().encodeToString(png)));
            mvc.perform(delete("/v1/me").header("Authorization", dono)).andExpect(status().isNoContent());
            UUID id = UUID.fromString(pet.substring(PETS.length() + 1));
            assertThat(db.sql("SELECT count(*) FROM pet_fotos WHERE pet_id=:id").param("id", id).query(Long.class).single())
                    .isZero();
            chat.verify();
        } finally {
            ReflectionTestUtils.setField(privacidade, "chat", original);
        }
    }

    private String criar(String token, String campos) throws Exception {
        String resposta = mvc.perform(post(PETS).header("Authorization", token).contentType(APPLICATION_JSON)
                        .content(petJson(campos)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return PETS + "/" + JsonPath.read(resposta, "$.id");
    }

    private String petJson(String campos) {
        return "{\"nome\":\"Bidu\",\"especie\":\"Cão\"" + campos + "}";
    }

    private MockMultipartFile arquivo(byte[] bytes) {
        return new MockMultipartFile("arquivo", "foto.png", "image/png", bytes);
    }

    private byte[] imagem(String formato) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), formato, bytes);
        return bytes.toByteArray();
    }

    private String tutor() {
        String uid = UUID.randomUUID().toString();
        usuarios.saveAndFlush(Usuario.builder().nome("Tutor teste").authUid(uid)
                .email(uid + "@example.test").papel(Papel.TUTOR).status(StatusUsuario.ATIVO)
                .termosVersao(Privacidade.VERSAO).build());
        when(decoder.decode(uid)).thenReturn(Jwt.withTokenValue(uid).header("alg", "RS256").subject(uid).build());
        return "Bearer " + uid;
    }
}
