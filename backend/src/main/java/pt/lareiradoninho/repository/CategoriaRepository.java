package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.Categoria;
import java.util.List;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {
    List<Categoria> findByAgregadoIsNullOrAgregadoId(Long agregadoId);
}