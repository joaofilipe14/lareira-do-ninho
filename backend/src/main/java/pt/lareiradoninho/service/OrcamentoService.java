package pt.lareiradoninho.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.Categoria;
import pt.lareiradoninho.domain.Transacao;
import pt.lareiradoninho.dto.AtualizarOrcamentoRequest;
import pt.lareiradoninho.dto.OrcamentoCategoriaDto;
import pt.lareiradoninho.repository.CategoriaRepository;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrcamentoService {

    private final CategoriaRepository categoriaRepository;
    private final PeriodoFinanceiroHelper periodoHelper;

    @PersistenceContext
    private final EntityManager em;

    @Transactional(readOnly = true)
    public List<OrcamentoCategoriaDto> listarMesAtual(UtilizadorAutenticado user) {
        Long agregadoId = user.agregadoId();
        YearMonth mesAtual = YearMonth.now(PeriodoFinanceiroHelper.LISBOA);
        var janela = periodoHelper.janelaAmplaMes(mesAtual.getYear(), mesAtual.getMonthValue());

        List<Transacao> candidatas = em.createQuery(
                        "SELECT t FROM Transacao t JOIN t.categoria c " +
                                "WHERE t.agregado.id = :agregadoId " +
                                "AND t.tipoMovimento = 'DESPESA' " +
                                "AND t.dataTransacao >= :inicio AND t.dataTransacao < :fimExclusivo", Transacao.class)
                .setParameter("agregadoId", agregadoId)
                .setParameter("inicio", janela.inicio())
                .setParameter("fimExclusivo", janela.fimExclusivo())
                .getResultList();

        Map<Long, BigDecimal> gastosPorCategoria = new HashMap<>();
        for (Transacao t : candidatas) {
            if (!periodoHelper.mesReferencia(t.getDataTransacao(), t.getTipoMovimento()).equals(mesAtual)) {
                continue;
            }
            Long catId = t.getCategoria().getId();
            gastosPorCategoria.merge(catId, t.getValor().abs(), BigDecimal::add);
        }

        return categoriaRepository.findByAgregadoIsNullOrAgregadoId(agregadoId).stream()
                .filter(c -> "DESPESA".equalsIgnoreCase(c.getTipo()))
                .map(c -> {
                    BigDecimal gasto = gastosPorCategoria.getOrDefault(c.getId(), BigDecimal.ZERO);
                    BigDecimal limite = c.getOrcamentoMensal();
                    boolean temLimite = limite != null && limite.compareTo(BigDecimal.ZERO) > 0;
                    boolean ignorarAlerta = Boolean.TRUE.equals(c.getExcluirAlertasDesvio());

                    BigDecimal limiteEfetivo = temLimite ? limite : null;
                    BigDecimal restante = temLimite ? limite.subtract(gasto) : BigDecimal.ZERO;
                    double pct = temLimite
                            ? gasto.multiply(BigDecimal.valueOf(100))
                            .divide(limite, 1, RoundingMode.HALF_UP)
                            .doubleValue()
                            : 0.0;
                    boolean ultrapassado = temLimite && !ignorarAlerta && gasto.compareTo(limite) > 0;

                    String cor = c.getCorHex() != null ? c.getCorHex() : "#f59e0b";
                    return new OrcamentoCategoriaDto(
                            c.getId(),
                            c.getNome(),
                            cor,
                            limiteEfetivo,
                            gasto,
                            restante,
                            pct,
                            ultrapassado,
                            ignorarAlerta
                    );
                })
                .toList();
    }

    @Transactional
    public void atualizarOrcamento(Long categoriaId, AtualizarOrcamentoRequest req, UtilizadorAutenticado user) {
        Categoria categoria = categoriaRepository.findById(categoriaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoria não encontrada."));

        if (categoria.getAgregado() != null && !categoria.getAgregado().getId().equals(user.agregadoId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sem permissão para alterar esta categoria.");
        }

        BigDecimal novoLimite = req.limiteMensal();
        if (novoLimite != null && novoLimite.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O limite mensal não pode ser negativo.");
        }

        categoria.setOrcamentoMensal(novoLimite != null ? novoLimite : BigDecimal.ZERO);
        if (req.ignorarAlertasDesvio() != null) {
            categoria.setExcluirAlertasDesvio(req.ignorarAlertasDesvio());
        }
        categoriaRepository.save(categoria);
    }
}