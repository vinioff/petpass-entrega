package com.petpass.api.domain.entity;

import com.petpass.api.domain.enums.Papel;
import com.petpass.api.domain.enums.StatusUsuario;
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
@Table(name = "usuarios")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** uid do usuário no Firebase Auth (claim "sub" do token). */
    @Column(nullable = false, unique = true)
    private String authUid;

    @Column(nullable = false)
    private String nome;

    @Column(nullable = false, unique = true)
    private String email;

    private String telefone;
    private String uf;
    private String cidade;
    private Integer municipioIbge;

    /** Caminho da foto no storage. O arquivo em si não fica no Postgres. */
    private String fotoPath;

    /** Quem define o papel é a API; o cliente nunca promove a própria conta. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Papel papel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusUsuario status;

    private LocalDateTime lgpdAceiteEm;
    private String termosVersao;

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime criadoEm;
}
