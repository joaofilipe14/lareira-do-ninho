package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.Agregado;

public interface AgregadoRepository extends JpaRepository<Agregado, Long> {
}