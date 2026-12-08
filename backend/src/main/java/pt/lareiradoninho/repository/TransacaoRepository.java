package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.Transacao;

public interface TransacaoRepository extends JpaRepository<Transacao, Long> {
    boolean existsByHashImportacao(String hashImportacao);
}