package com.petpass.api.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "planos")
@Getter
@Setter
@NoArgsConstructor
public class Plano {

    @Id
    private String codigo;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal precoMensal;

    // SMALLINT no banco: o Hibernate (ddl-auto: validate) exige Short aqui.
    @Column(nullable = false)
    private Short vouchersMes;

    @Column(nullable = false)
    private Short descontoPct;

    @ManyToMany
    @JoinTable(name = "plano_servicos",
            joinColumns = @JoinColumn(name = "plano_codigo"),
            inverseJoinColumns = @JoinColumn(name = "servico_codigo"))
    private Set<Servico> servicos = new LinkedHashSet<>();
}
