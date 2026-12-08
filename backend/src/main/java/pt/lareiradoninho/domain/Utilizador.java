package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "utilizadores")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Utilizador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agregado_id", nullable = false)
    private Agregado agregado;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "salario_base", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal salarioBase = BigDecimal.ZERO;

    @Column(name = "subsidio_alimentacao", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal subsidioAlimentacao = BigDecimal.ZERO;

    @Column(name = "seguro_capitalizacao", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal seguroCapitalizacao = BigDecimal.ZERO;

    @Column(nullable = false)
    @Builder.Default
    private Boolean ativo = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private OffsetDateTime createdAt = OffsetDateTime.now();
}