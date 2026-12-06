package com.petpass.api.application.mapa;

import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import jakarta.validation.constraints.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import com.petpass.api.domain.exception.ApiException;
import com.petpass.api.domain.exception.CodigoErro;

@RestController
@RequestMapping("/v1/mapa")
@RequiredArgsConstructor
public class MapaController {
    private static final String COLUNAS = """
            SELECT id, nome, categoria, logo_imagem_id, capa_imagem_id, endereco, bairro, cep, telefone,
                   horario, descricao, uf, cidade, municipio_ibge, latitude, longitude,
            """;
    private static final String PUBLICAS = """
            FROM estabelecimentos WHERE ativo AND latitude IS NOT NULL AND longitude IS NOT NULL
            """;
    private static final String PONTO = "CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography)";
    private final JdbcClient jdbc;

    @GetMapping
    public List<LojaPublica> listar(jakarta.servlet.http.HttpServletResponse resposta,
            @RequestParam(defaultValue="") @Size(max=2) String uf,
            @RequestParam(defaultValue="") @Size(max=120) String cidade,
            @RequestParam(required=false) CategoriaEstabelecimento categoria,
            @RequestParam(required=false) @DecimalMin("-90") @DecimalMax("90") Double lat,
            @RequestParam(required=false) @DecimalMin("-180") @DecimalMax("180") Double lng,
            @RequestParam(defaultValue="25") @DecimalMin("1") @DecimalMax("100") double raioKm) {
        if ((lat == null) != (lng == null)) throw new ApiException(HttpStatus.BAD_REQUEST, CodigoErro.INVALID_REQUEST, "Informe as duas coordenadas");
        boolean usarRaio = lat != null;
        String distancia = " CASE WHEN :raio THEN ST_Distance(geog, " + PONTO + ") / 1000 ELSE NULL END AS distancia ";
        var lista = jdbc.sql(COLUNAS + distancia + PUBLICAS + """
                AND (:uf = '' OR uf = :uf)
                AND (:cidade = '' OR lower(cidade) = lower(:cidade))
                AND (:categoria = '' OR categoria = :categoria)
                AND (NOT :raio OR ST_DWithin(geog, %s, :metros))
                ORDER BY distancia NULLS LAST, nome, id LIMIT 501
                """.formatted(PONTO))
                .param("uf", uf).param("cidade", cidade)
                .param("categoria", categoria == null ? "" : categoria.name())
                .param("raio", usarRaio).param("lat", usarRaio ? lat : 0d).param("lng", usarRaio ? lng : 0d)
                .param("metros", raioKm * 1000).query(MapaController::mapear).list();
        resposta.setHeader("X-Resultados-Truncados", String.valueOf(lista.size() > 500));
        return lista.subList(0, Math.min(500, lista.size()));
    }

    @GetMapping("/{id}")
    public LojaPublica detalhe(@PathVariable UUID id) {
        return jdbc.sql(COLUNAS + " NULL::double precision AS distancia " + PUBLICAS + " AND id = :id")
                .param("id", id).query(MapaController::mapear).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CodigoErro.MERCHANT_NOT_FOUND, "Loja indisponível no mapa"));
    }

    private static LojaPublica mapear(ResultSet rs, int row) throws SQLException {
        return new LojaPublica(rs.getObject("id", UUID.class), rs.getString("nome"), rs.getString("categoria"),
                imagem(rs, "logo_imagem_id"), imagem(rs, "capa_imagem_id"), rs.getString("endereco"),
                rs.getString("bairro"), rs.getString("cep"), rs.getString("telefone"), rs.getString("horario"),
                rs.getString("descricao"), rs.getString("uf"), rs.getString("cidade"),
                rs.getObject("municipio_ibge", Integer.class), rs.getDouble("latitude"), rs.getDouble("longitude"),
                rs.getObject("distancia", Double.class));
    }

    private static String imagem(ResultSet rs, String coluna) throws SQLException {
        UUID id = rs.getObject(coluna, UUID.class);
        return id == null ? null : "/v1/imagens/" + id;
    }

    public record LojaPublica(UUID id, String nome, String categoria, String logoUrl, String capaUrl, String endereco,
            String bairro, String cep, String telefone, String horario, String descricao, String uf, String cidade,
            Integer municipioIbge, double latitude, double longitude, Double distanciaKm) {}
}
