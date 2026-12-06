package com.petpass.api.application.usuarios;

import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;
import com.petpass.api.infra.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/v1/me")
public class Privacidade {
    public static final String VERSAO = "2026-12-01";
    private final UsuarioRepository usuarios;
    private final JdbcClient db;
    private final RestClient chat;

    public Privacidade(UsuarioRepository usuarios, JdbcClient db,
                       @Value("${PETPASS_CHAT_URL:http://chat:5000}") String chatUrl) {
        this.usuarios = usuarios;
        this.db = db;
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(90000);
        chat = RestClient.builder().baseUrl(chatUrl).requestFactory(factory).build();
    }

    static void validarVersao(String versao) {
        if (!VERSAO.equals(versao)) throw new ApiException(HttpStatus.CONFLICT,CodigoErro.INVALID_REQUEST,
                "Leia e aceite a versão atual dos termos");
    }

    private UUID id(Jwt jwt) {
        return usuarios.findByAuthUid(jwt.getSubject()).orElseThrow(() -> new ApiException(
            HttpStatus.NOT_FOUND,CodigoErro.INVALID_REQUEST,"Conta não encontrada")).getId();
    }

    @PostMapping("/termos")
    @Transactional
    public Map<String,String> aceitar(@AuthenticationPrincipal Jwt jwt, @RequestBody Map<String,String> pedido) {
        validarVersao(pedido.get("versao"));
        var usuario = usuarios.findWithLockById(id(jwt)).orElseThrow();
        usuario.setTermosVersao(VERSAO);
        usuario.setLgpdAceiteEm(LocalDateTime.now());
        return Map.of("versao",VERSAO);
    }

    private List<Map<String,Object>> linhas(String sql,UUID id) {
        return db.sql(sql).param("id",id).query().listOfRows();
    }

    private ApiException chatIndisponivel() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE,CodigoErro.TEMPORARILY_UNAVAILABLE,
                "Aguarde a conexão com o chat e tente novamente para incluir todos os seus dados.");
    }

    @GetMapping("/dados")
    @Transactional(readOnly=true)
    public Map<String,Object> exportar(@AuthenticationPrincipal Jwt jwt) {
        UUID id = id(jwt);
        Map<String,Object> dados = new LinkedHashMap<>();
        dados.put("perfil",linhas("SELECT * FROM usuarios WHERE id=:id",id));
        dados.put("pets",linhas("""
                SELECT pets.*, pet_fotos.content_type AS foto_tipo, pet_fotos.conteudo AS foto_conteudo
                FROM pets LEFT JOIN pet_fotos ON pet_fotos.pet_id=pets.id
                WHERE usuario_id=:id
                """,id));
        dados.put("assinaturas",linhas("SELECT * FROM assinaturas WHERE usuario_id=:id",id));
        dados.put("pagamentos",linhas("SELECT p.* FROM pagamentos p JOIN assinaturas a ON a.id=p.assinatura_id WHERE a.usuario_id=:id",id));
        dados.put("vouchers",linhas("SELECT * FROM consumos WHERE usuario_id=:id",id));
        dados.put("lojas",linhas("""
            SELECT id,nome,cnpj,categoria,endereco,telefone,uf,cidade,cep,bairro,descricao,horario,
            latitude,longitude,ativo,decisao_motivo,criado_em FROM estabelecimentos WHERE proprietario_id=:id
            """,id));
        dados.put("imagens",linhas("""
            SELECT i.id,i.content_type,encode(i.conteudo,'base64') AS base64 FROM imagens i JOIN estabelecimentos e
            ON i.id IN (e.logo_imagem_id,e.capa_imagem_id) WHERE e.proprietario_id=:id
            """,id));
        try {
            dados.put("assistente",chat.get().uri("/interno/dados").headers(h -> h.setBearerAuth(jwt.getTokenValue()))
                .retrieve().body(Map.class));
        } catch (RestClientException e) { throw chatIndisponivel(); }
        return dados;
    }

    private void executar(String sql,UUID id) { db.sql(sql).param("id",id).update(); }

    @DeleteMapping
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@AuthenticationPrincipal Jwt jwt) {
        UUID id = id(jwt);
        usuarios.findWithLockById(id).orElseThrow();
        try {
            chat.delete().uri("/interno/encerrar").headers(h -> h.setBearerAuth(jwt.getTokenValue()))
                .retrieve().toBodilessEntity();
        } catch (RestClientException e) { throw chatIndisponivel(); }

        var fotos = db.sql("""
            SELECT i.id FROM imagens i JOIN estabelecimentos e ON i.id IN (e.logo_imagem_id,e.capa_imagem_id)
            WHERE e.proprietario_id=:id
            """).param("id",id).query(UUID.class).list();
        executar("""
            UPDATE estabelecimentos SET ativo=false,proprietario_id=null,nome='Loja excluída',cnpj=null,endereco=null,
            telefone=null,uf=null,cidade=null,cep=null,bairro=null,descricao=null,horario=null,latitude=null,longitude=null,
            municipio_ibge=null,decisao_motivo=null,logo_imagem_id=null,capa_imagem_id=null WHERE proprietario_id=:id
            """,id);
        for (UUID foto : fotos) executar("DELETE FROM imagens WHERE id=:id AND NOT EXISTS (SELECT 1 FROM estabelecimentos WHERE :id IN (logo_imagem_id,capa_imagem_id))",foto);
        executar("UPDATE estabelecimentos SET decisao_por=null WHERE decisao_por=:id",id);
        executar("UPDATE consumos SET cancelado_por=null,cancelado_motivo=null WHERE cancelado_por=:id",id);
        executar("UPDATE checkin_sessoes SET usuario_id=null WHERE usuario_id=:id",id);
        boolean contratos = db.sql("SELECT EXISTS (SELECT 1 FROM assinaturas WHERE usuario_id=:id)")
            .param("id",id).query(Boolean.class).single();
        if (contratos) {
            UUID anonimo = db.sql("""
                INSERT INTO usuarios(auth_uid,nome,email,papel,status)
                VALUES ('encerrada:'||gen_random_uuid(),'Conta encerrada',gen_random_uuid()||'@invalid.invalid','TUTOR','PENDENTE')
                RETURNING id
                """).query(UUID.class).single();
            db.sql("UPDATE assinaturas SET usuario_id=:anon,status='CANCELADA',fim=coalesce(fim,current_date),proxima_renovacao=null WHERE usuario_id=:id")
                .param("anon",anonimo).param("id",id).update();
            db.sql("UPDATE consumos SET usuario_id=:anon,cancelado_motivo=null WHERE usuario_id=:id")
                .param("anon",anonimo).param("id",id).update();
        }
        executar("DELETE FROM usuarios WHERE id=:id",id);
    }
}
