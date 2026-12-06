package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.CheckinSessao;
import com.petpass.api.domain.enums.StatusCheckin;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CheckinSessaoRepository extends JpaRepository<CheckinSessao, UUID> {

    Optional<CheckinSessao> findByIdAndEstabelecimentoId(UUID id, UUID estabelecimentoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CheckinSessao> findWithLockByIdAndEstabelecimentoId(UUID id, UUID estabelecimentoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CheckinSessao> findWithLockByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CheckinSessao> findWithLockByCodigoAndStatus(String codigo, StatusCheckin status);

    /** Repetição do mesmo resgate (toque duplo): a sessão que este tutor acabou de consumir com esse código. */
    Optional<CheckinSessao> findFirstByCodigoAndUsuarioIdAndStatusOrderByConsumidoEmDesc(
            String codigo, UUID usuarioId, StatusCheckin status);

    Optional<CheckinSessao> findFirstByCodigoAndExpiraEmAfterOrderByCriadoEmDesc(String codigo, Instant limite);

    boolean existsByCodigoAndStatus(String codigo, StatusCheckin status);

    /** Libera os códigos de sessões vencidas (o índice único vale só para PENDENTE). */
    @Modifying
    @Transactional
    @Query("update CheckinSessao c set c.status = com.petpass.api.domain.enums.StatusCheckin.EXPIRADO "
            + "where c.status = com.petpass.api.domain.enums.StatusCheckin.PENDENTE and c.expiraEm < :agora")
    int expirarVencidos(@Param("agora") Instant agora);
}
