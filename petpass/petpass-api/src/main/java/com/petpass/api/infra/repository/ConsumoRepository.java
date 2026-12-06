package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.Consumo;
import com.petpass.api.domain.enums.StatusConsumo;
import com.petpass.api.domain.projection.AtendimentoLinha;
import com.petpass.api.domain.projection.ConsumoTutorLinha;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ConsumoRepository extends JpaRepository<Consumo, UUID> {

    long countByUsuarioIdAndMesReferenciaAndStatus(UUID usuarioId, LocalDate mesReferencia, StatusConsumo status);

    Optional<Consumo> findByCheckinId(UUID checkinId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Consumo> findWithLockByIdAndEstabelecimentoId(UUID id, UUID estabelecimentoId);

    /** Atendimentos da loja no período [de, ate). "servico" vazio significa todos os serviços. */
    @Query(value = """
            select new com.petpass.api.domain.projection.AtendimentoLinha(
                c.id, c.criadoEm, u.nome, a.planoCodigo, c.servicoCodigo, s.nome, c.status, c.valorRepasse)
            from Consumo c
            join Usuario u on u.id = c.usuarioId
            join Assinatura a on a.id = c.assinaturaId
            join Servico s on s.codigo = c.servicoCodigo
            where c.estabelecimentoId = :loja and c.criadoEm >= :de and c.criadoEm < :ate
              and (:servico = '' or c.servicoCodigo = :servico)
            order by c.criadoEm desc
            """,
            countQuery = """
            select count(c) from Consumo c
            where c.estabelecimentoId = :loja and c.criadoEm >= :de and c.criadoEm < :ate
              and (:servico = '' or c.servicoCodigo = :servico)
            """)
    Page<AtendimentoLinha> listarDaLoja(@Param("loja") UUID loja, @Param("de") Instant de, @Param("ate") Instant ate,
                                        @Param("servico") String servico, Pageable pageable);

    /** Histórico do tutor no período [de, ate). */
    @Query(value = """
            select new com.petpass.api.domain.projection.ConsumoTutorLinha(
                c.id, c.criadoEm, e.nome, c.servicoCodigo, s.nome, c.status)
            from Consumo c
            join Estabelecimento e on e.id = c.estabelecimentoId
            join Servico s on s.codigo = c.servicoCodigo
            where c.usuarioId = :tutor and c.criadoEm >= :de and c.criadoEm < :ate
            order by c.criadoEm desc
            """,
            countQuery = """
            select count(c) from Consumo c
            where c.usuarioId = :tutor and c.criadoEm >= :de and c.criadoEm < :ate
            """)
    Page<ConsumoTutorLinha> historicoDoTutor(@Param("tutor") UUID tutor, @Param("de") Instant de,
                                             @Param("ate") Instant ate, Pageable pageable);
}
