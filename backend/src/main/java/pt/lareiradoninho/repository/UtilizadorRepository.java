package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.Utilizador;
import java.util.List;
import java.util.Optional;

public interface UtilizadorRepository extends JpaRepository<Utilizador, Long> {
    Optional<Utilizador> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<Utilizador> findByAgregadoIdAndAtivoTrue(Long agregadoId);
}