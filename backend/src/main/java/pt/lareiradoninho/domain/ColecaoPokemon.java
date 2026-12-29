package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Setter
@Getter
@Entity
@Table(name = "colecoes_pokemon")
public class ColecaoPokemon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agregado_id", nullable = false)
    private Long agregadoId;

    @Column(nullable = false, length = 140)
    private String nome;

    @Column(length = 30)
    private String codigo;

    private Integer ano;

    @Column(name = "total_cartas", nullable = false)
    private Integer totalCartas = 0;

    @Column(name = "imagem_url", columnDefinition = "TEXT")
    private String imagemUrl;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

}