package com.petpass.api.infra.repository;

import com.petpass.api.domain.entity.Assinatura;
import com.petpass.api.domain.enums.StatusAssinatura;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface AssinaturaRepository extends JpaRepository<Assinatura, UUID> {

    Optional<Assinatura> findByUsuarioIdAndStatus(UUID usuarioId, StatusAssinatura status);

    Optional<Assinatura> findByUsuarioIdAndStatusNot(UUID usuarioId, StatusAssinatura status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Assinatura> findWithLockByUsuarioIdAndStatusNot(UUID usuarioId, StatusAssinatura status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Assinatura> findWithLockByIdAndUnidadeAdesaoId(UUID id, UUID unidadeAdesaoId);

    /** SELECT ... FOR UPDATE: resgates simultâneos do mesmo tutor ficam em fila e não gastam a última cota duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Assinatura> findWithLockByUsuarioIdAndStatus(UUID usuarioId, StatusAssinatura status);
}
