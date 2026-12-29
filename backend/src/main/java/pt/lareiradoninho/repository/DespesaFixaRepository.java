package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.DespesaFixa;

import java.util.List;
import java.util.Optional;

public interface DespesaFixaRepository extends JpaRepository<DespesaFixa, Long> {

    List<DespesaFixa> findByAgregadoIdOrderByDiaPrevistoAscIdAsc(Long agregadoId);

    List<DespesaFixa> findByAgregadoIdAndAtivaTrueOrderByDiaPrevistoAscIdAsc(Long agregadoId);

    Optional<DespesaFixa> findByIdAndAgregadoId(Long id, Long agregadoId);
}