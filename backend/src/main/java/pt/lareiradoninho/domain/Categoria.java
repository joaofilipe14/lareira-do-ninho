package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "categorias")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Categoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "agregado_id")
    private Agregado agregado;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(name = "orcamento_mensal", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal orcamentoMensal = BigDecimal.ZERO;

    @Column(name = "excluir_alertas_desvio", nullable = false)
    @Builder.Default
    private Boolean excluirAlertasDesvio = false;

    @Column(name = "cor_hex", nullable = false, length = 7)
    @Builder.Default
    private String corHex = "#94a3b8";
}