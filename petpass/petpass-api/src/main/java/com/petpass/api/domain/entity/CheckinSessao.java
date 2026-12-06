package com.petpass.api.domain.entity;

import com.petpass.api.domain.enums.StatusCheckin;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

/** Sessão de check-in gerada pelo lojista (QR + código de 5 dígitos) e resgatada pelo tutor. */
@Entity
@Table(name = "checkin_sessoes")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CheckinSessao {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID estabelecimentoId;

    @Column(nullable = false)
    private String servicoCodigo;

    /** SHA-256 (hex) do token do QR. O token em si só existe na resposta da geração. */
    @Column(name = "token", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** Código curto para digitação manual. Vale só enquanto a sessão está PENDENTE. */
    @Column(nullable = false, length = 5)
    private String codigo;

    @Column(nullable = false)
    private Instant expiraEm;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusCheckin status = StatusCheckin.PENDENTE;

    /** Tutor que resgatou. */
    private UUID usuarioId;

    private Instant consumidoEm;

    private Instant canceladoEm;

    @CreatedDate
    @Column(updatable = false)
    private Instant criadoEm;
}
