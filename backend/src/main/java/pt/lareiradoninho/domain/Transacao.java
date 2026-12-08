package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "transacoes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Transacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agregado_id", nullable = false)
    private Agregado agregado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id", nullable = false)
    private Conta conta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conta_destino_id")
    private Conta contaDestino;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pagador_id")
    private Utilizador pagador;

    @Column(name = "tipo_movimento", nullable = false, length = 20)
    private String tipoMovimento; // 'RECEITA', 'DESPESA', 'TRANSFERENCIA'

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;

    @Column(columnDefinition = "TEXT")
    private String descricao;

    @Column(name = "data_transacao", nullable = false)
    @Builder.Default
    private OffsetDateTime dataTransacao = OffsetDateTime.now();

    @Column(name = "e_partilhado", nullable = false)
    @Builder.Default
    private Boolean ePartilhado = true;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String visibilidade = "PARTILHADO";

    @Column(name = "visivel_apos")
    private LocalDate visivelApos;

    @Column(columnDefinition = "TEXT")
    private String etiquetas;

    @Column(name = "hash_importacao", unique = true, length = 64)
    private String hashImportacao;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private OffsetDateTime createdAt = OffsetDateTime.now();
}