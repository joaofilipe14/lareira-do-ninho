package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.ColecaoPokemon;

import java.util.List;
import java.util.Optional;

public interface ColecaoPokemonRepository extends JpaRepository<ColecaoPokemon, Long> {
    List<ColecaoPokemon> findByAgregadoIdOrderByAnoDescNomeAsc(Long agregadoId);
    Optional<ColecaoPokemon> findByIdAndAgregadoId(Long id, Long agregadoId);
    boolean existsByAgregadoIdAndNomeIgnoreCase(Long agregadoId, String nome);
}