package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Setter
@Getter
@Entity
@Table(name = "cartas_pokemon")
public class CartaPokemon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "colecao_id", nullable = false)
    private ColecaoPokemon colecao;

    @Column(name = "agregado_id", nullable = false)
    private Long agregadoId;

    @Column(name = "numero_carta", length = 30)
    private String numeroCarta;

    @Column(nullable = false, length = 160)
    private String nome;

    @Column(length = 60)
    private String raridade;

    @Column(nullable = false, length = 20)
    private String idioma = "EN";

    @Column(nullable = false, length = 30)
    private String estado = "NM";

    @Column(nullable = false, length = 20)
    private String variante = "STANDARD";

    @Column(nullable = false)
    private Integer quantidade = 0;

    @Column(name = "preco_medio", nullable = false, precision = 12, scale = 2)
    private BigDecimal precoMedio = BigDecimal.ZERO;

    @Column(name = "data_atualizacao_preco")
    private OffsetDateTime dataAtualizacaoPreco;

    @Column(name = "imagem_url", columnDefinition = "TEXT")
    private String imagemUrl;

    @Column(columnDefinition = "TEXT")
    private String notas;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

}