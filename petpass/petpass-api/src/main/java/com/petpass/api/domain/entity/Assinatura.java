package com.petpass.api.domain.entity;

import com.petpass.api.domain.enums.StatusAssinatura;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "assinaturas")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Assinatura {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID usuarioId;

    @Column(nullable = false)
    private String planoCodigo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusAssinatura status;

    @Column(nullable = false)
    private LocalDate inicio;

    private LocalDate fim;
    private LocalDate proximaRenovacao;

    @Column(updatable = false)
    private UUID unidadeAdesaoId;

    /** Preço e cota do plano no dia da contratação (mudanças futuras do plano não alteram este contrato). */
    @Column(precision = 8, scale = 2)
    private BigDecimal precoAplicado;

    private Short vouchersMesAplicado;

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime criadoEm;
}
