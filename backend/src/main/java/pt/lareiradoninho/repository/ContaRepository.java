package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.lareiradoninho.domain.Conta;

import java.util.List;
import java.util.Optional;

public interface ContaRepository extends JpaRepository<Conta, Long> {
    Optional<Conta> findByIdAndAgregadoId(Long id, Long agregadoId);

    @Query("SELECT c FROM Conta c LEFT JOIN FETCH c.dono WHERE c.agregado.id = :agregadoId ORDER BY c.eConjunta DESC, c.nome ASC")
    List<Conta> findByAgregadoIdWithDono(@Param("agregadoId") Long agregadoId);
}