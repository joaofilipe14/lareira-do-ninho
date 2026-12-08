package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "contas")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Conta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agregado_id", nullable = false)
    private Agregado agregado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dono_id")
    private Utilizador dono;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String banco = "OUTRO";

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String tipo = "CORRENTE";

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String origem = "IMPORTADA";

    @Column(name = "e_conjunta", nullable = false)
    @Builder.Default
    private Boolean eConjunta = false;

    @Column(name = "saldo_atual", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal saldoAtual = BigDecimal.ZERO;

    @Column(name = "data_saldo_manual")
    private OffsetDateTime dataSaldoManual;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String visibilidade = "PARTILHADO";

    @Column(name = "visivel_apos")
    private LocalDate visivelApos;

    @Column(nullable = false)
    @Builder.Default
    private Boolean ativa = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private OffsetDateTime createdAt = OffsetDateTime.now();
}