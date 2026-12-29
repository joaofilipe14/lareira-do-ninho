package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.lareiradoninho.domain.CartaPokemon;

import java.util.List;
import java.util.Optional;

public interface CartaPokemonRepository extends JpaRepository<CartaPokemon, Long> {

    @Query("SELECT c FROM CartaPokemon c JOIN FETCH c.colecao col " +
            "WHERE c.agregadoId = :agregadoId " +
            "AND (:colecaoId IS NULL OR col.id = :colecaoId) " +
            "ORDER BY col.nome ASC, c.numeroCarta ASC NULLS LAST, c.variante ASC, c.nome ASC")
    List<CartaPokemon> pesquisarPorAgregado(@Param("agregadoId") Long agregadoId,
                                            @Param("colecaoId") Long colecaoId);

    Optional<CartaPokemon> findByIdAndAgregadoId(Long id, Long agregadoId);
}