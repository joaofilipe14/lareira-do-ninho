package pt.lareiradoninho.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.lareiradoninho.domain.Transacao;

import java.time.OffsetDateTime;
import java.util.List;

public interface TransacaoRepository extends JpaRepository<Transacao, Long> {
    boolean existsByHashImportacao(String hashImportacao);
    boolean existsByHashImportacaoStartingWith(String prefixoHash);
    List<Transacao> findByAgregadoIdAndDataTransacaoGreaterThanEqualAndDataTransacaoLessThanOrderByDataTransacaoDesc(
            Long agregadoId,
            OffsetDateTime inicio,
            OffsetDateTime fimExclusivo
    );
}