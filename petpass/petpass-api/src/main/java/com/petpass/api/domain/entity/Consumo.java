package com.petpass.api.domain.entity;

import com.petpass.api.domain.enums.StatusConsumo;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Atendimento: um voucher consumido. Base da cota mensal e dos relatórios. Nunca é apagado, só cancelado. */
@Entity
@Table(name = "consumos")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Consumo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID checkinId;

    @Column(nullable = false)
    private UUID assinaturaId;

    @Column(nullable = false)
    private UUID usuarioId;

    @Column(nullable = false)
    private UUID estabelecimentoId;

    @Column(nullable = false)
    private String servicoCodigo;

    /** Primeiro dia do mês (America/Sao_Paulo) em que a cota foi usada. */
    @Column(nullable = false)
    private LocalDate mesReferencia;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusConsumo status = StatusConsumo.VALIDADO;

    /** Snapshot do repasse no momento do resgate. Nulo enquanto o valor por serviço não for definido. */
    @Column(precision = 8, scale = 2)
    private BigDecimal valorRepasse;

    private Instant canceladoEm;

    private UUID canceladoPor;

    @Column(length = 200)
    private String canceladoMotivo;

    @CreatedDate
    @Column(updatable = false)
    private Instant criadoEm;
}
