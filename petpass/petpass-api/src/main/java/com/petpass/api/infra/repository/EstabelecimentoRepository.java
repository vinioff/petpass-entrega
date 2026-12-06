package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.Estabelecimento;
import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import com.petpass.api.infra.repository.specs.EstabelecimentoSpecs;
import com.petpass.api.infra.repository.specs.GenericSpecs;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EstabelecimentoRepository
        extends JpaRepository<Estabelecimento, UUID>, JpaSpecificationExecutor<Estabelecimento> {

    Optional<Estabelecimento> findByProprietarioId(UUID proprietarioId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Estabelecimento> findWithLockById(UUID id);

    List<Estabelecimento> findTop100ByAtivoFalseAndDecisaoEmIsNullOrderByCriadoEmAsc();

    boolean existsByCnpj(String cnpj);

    /**
     * Mesmo padrão do ImageRepository da aula (Specifications opcionais):
     * SELECT * FROM ESTABELECIMENTOS WHERE ATIVO
     *   [AND CATEGORIA = ?] [AND NOME LIKE ?]
     */
    default List<Estabelecimento> buscar(CategoriaEstabelecimento categoria, String query) {
        Specification<Estabelecimento> spec = Specification.where(GenericSpecs.conjunction());
        spec = spec.and(EstabelecimentoSpecs.ativo());

        if (categoria != null) {
            spec = spec.and(EstabelecimentoSpecs.categoriaEqual(categoria));
        }
        if (StringUtils.hasText(query)) {
            spec = spec.and(EstabelecimentoSpecs.nomeLike(query));
        }
        return findAll(spec);
    }

    /** Parceiros ativos dentro de um raio (em metros), do mais perto ao mais longe. Usa PostGIS. */
    @Query(value = """
            SELECT e.*
            FROM estabelecimentos e
            WHERE e.ativo = true
              AND ST_DWithin(e.geog, CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography), :raioMetros)
            ORDER BY ST_Distance(e.geog, CAST(ST_SetSRID(ST_MakePoint(:lng, :lat), 4326) AS geography))
            """, nativeQuery = true)
    List<Estabelecimento> buscarProximos(@Param("lat") double lat,
                                         @Param("lng") double lng,
                                         @Param("raioMetros") double raioMetros);
}
