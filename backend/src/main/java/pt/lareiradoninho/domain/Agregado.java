package pt.lareiradoninho.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "agregados")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Agregado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    @Builder.Default
    private String nome = "Lareira do Ninho";

    @Column(name = "regra_divisao", nullable = false, length = 20)
    @Builder.Default
    private String regraDivisao = "METADE";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private OffsetDateTime createdAt = OffsetDateTime.now();
}