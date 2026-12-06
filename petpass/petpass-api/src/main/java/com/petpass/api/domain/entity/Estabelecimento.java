package com.petpass.api.domain.entity;

import com.petpass.api.domain.enums.CategoriaEstabelecimento;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "estabelecimentos")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Estabelecimento {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID proprietarioId;

    @Column(nullable = false)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoriaEstabelecimento categoria;

    /** Só dígitos (14). */
    private String cnpj;

    private String endereco;

    private String telefone;
    private String uf;
    private Integer municipioIbge;
    private String cidade;
    private String cep;
    private String bairro;
    private String descricao;
    private String horario;
    private String decisaoMotivo;
    private UUID decisaoPor;
    private java.time.Instant decisaoEm;

    public String credenciamento() {
        if (Boolean.TRUE.equals(ativo)) return "APROVADA";
        return decisaoMotivo == null ? "PENDENTE" : "RECUSADA";
    }

    /** Opcionais: o cadastro do portal ainda não pede endereço. Sem coordenadas, a loja não entra na busca por raio. */
    private Double latitude;

    private Double longitude;

    /** false enquanto o credenciamento não for aprovado. */
    @Builder.Default
    @Column(nullable = false)
    private Boolean ativo = true;

    private UUID logoImagemId;

    private UUID capaImagemId;

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime criadoEm;
}
