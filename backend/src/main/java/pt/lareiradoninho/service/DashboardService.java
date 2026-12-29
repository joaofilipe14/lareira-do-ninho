package pt.lareiradoninho.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.lareiradoninho.domain.Conta;
import pt.lareiradoninho.domain.Transacao;
import pt.lareiradoninho.dto.DashboardRestanteDto;
import pt.lareiradoninho.dto.DashboardResumoDto;
import pt.lareiradoninho.dto.DespesaFixaDto;
import pt.lareiradoninho.dto.GastoCategoriaGraficoDto;
import pt.lareiradoninho.repository.ContaRepository;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final ContaRepository contaRepository;
    private final PeriodoFinanceiroHelper periodoHelper;
    private final DespesaFixaService despesaFixaService;

    @PersistenceContext
    private final EntityManager em;

    @Transactional(readOnly = true)
    public DashboardResumoDto obterResumo(UtilizadorAutenticado user) {
        Long agregadoId = user.agregadoId();
        LocalDate hoje = LocalDate.now(PeriodoFinanceiroHelper.LISBOA);
        YearMonth mesAtual = YearMonth.from(hoje);
        var janelaMes = periodoHelper.janelaAmplaMes(mesAtual.getYear(), mesAtual.getMonthValue());

        // 1. Contas
        List<Conta> contas = contaRepository.findByAgregadoIdWithDono(agregadoId);
        BigDecimal saldoTotal = contas.stream()
                .map(Conta::getSaldoAtual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<DashboardResumoDto.ContaResumo> contasDto = contas.stream()
                .map(c -> new DashboardResumoDto.ContaResumo(
                        c.getId(),
                        c.getNome(),
                        c.getBanco(),
                        c.getTipo(),
                        c.getSaldoAtual(),
                        Boolean.TRUE.equals(c.getEConjunta()),
                        c.getDono() != null ? c.getDono().getNome() : "Conjunta"
                )).toList();

        // 2. Receitas e Despesas do mês de referência atual (inclui receitas de dia 22/30 do mês anterior)
        List<Transacao> candidatasMes = em.createQuery(
                        "SELECT t FROM Transacao t " +
                                "WHERE t.agregado.id = :agregadoId " +
                                "AND t.dataTransacao >= :inicio AND t.dataTransacao < :fimExclusivo " +
                                "AND t.tipoMovimento IN ('RECEITA', 'DESPESA')", Transacao.class)
                .setParameter("agregadoId", agregadoId)
                .setParameter("inicio", janelaMes.inicio())
                .setParameter("fimExclusivo", janelaMes.fimExclusivo())
                .getResultList();

        BigDecimal receitas = BigDecimal.ZERO;
        BigDecimal despesasAbs = BigDecimal.ZERO;

        for (Transacao t : candidatasMes) {
            YearMonth ref = periodoHelper.mesReferencia(t.getDataTransacao(), t.getTipoMovimento());
            if (!ref.equals(mesAtual)) continue;

            if ("RECEITA".equalsIgnoreCase(t.getTipoMovimento())) {
                receitas = receitas.add(t.getValor());
            } else if ("DESPESA".equalsIgnoreCase(t.getTipoMovimento())) {
                despesasAbs = despesasAbs.add(t.getValor().abs());
            }
        }

        BigDecimal poupanca = receitas.subtract(despesasAbs);

        // 3. Quanto posso gastar hoje (Orçamento diário disponível até ao fim do mês)
        int diasRestantes = Math.max(1, (int) ChronoUnit.DAYS.between(hoje, mesAtual.atEndOfMonth()) + 1);

        BigDecimal disponivelDiario = BigDecimal.ZERO;
        if (poupanca.compareTo(BigDecimal.ZERO) > 0) {
            disponivelDiario = poupanca.divide(BigDecimal.valueOf(diasRestantes), 2, RoundingMode.HALF_UP);
        }

        // 4. Últimas transações
        List<Object[]> transacoesRaw = em.createQuery(
                        "SELECT t.id, t.descricao, t.valor, t.tipoMovimento, t.dataTransacao, " +
                                "COALESCE(c.nome, 'Sem categoria'), COALESCE(c.corHex, '#94a3b8'), ct.nome " +
                                "FROM Transacao t " +
                                "LEFT JOIN t.categoria c " +
                                "JOIN t.conta ct " +
                                "WHERE t.agregado.id = :agregadoId " +
                                "ORDER BY t.dataTransacao DESC, t.id DESC", Object[].class)
                .setParameter("agregadoId", agregadoId)
                .setMaxResults(8)
                .getResultList();

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        List<DashboardResumoDto.UltimaTransacao> ultimasTransacoes = transacoesRaw.stream()
                .map(row -> new DashboardResumoDto.UltimaTransacao(
                        (Long) row[0],
                        (String) row[1],
                        (BigDecimal) row[2],
                        (String) row[3],
                        ((OffsetDateTime) row[4]).atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).format(fmt),
                        (String) row[5],
                        (String) row[6],
                        (String) row[7]
                )).toList();

        return new DashboardResumoDto(
                saldoTotal,
                receitas,
                despesasAbs,
                poupanca,
                disponivelDiario,
                diasRestantes,
                contasDto,
                ultimasTransacoes
        );
    }

    @Transactional(readOnly = true)
    public DashboardRestanteDto obterRestanteMes(UtilizadorAutenticado user) {
        Long agregadoId = user.agregadoId();
        LocalDate hoje = LocalDate.now(PeriodoFinanceiroHelper.LISBOA);
        YearMonth mesAtual = YearMonth.from(hoje);
        var janelaMes = periodoHelper.janelaAmplaMes(mesAtual.getYear(), mesAtual.getMonthValue());

        List<Transacao> candidatas = em.createQuery(
                        "SELECT t FROM Transacao t " +
                                "WHERE t.agregado.id = :agregadoId " +
                                "AND t.dataTransacao >= :inicio AND t.dataTransacao < :fimExclusivo " +
                                "AND t.tipoMovimento IN ('RECEITA', 'DESPESA')", Transacao.class)
                .setParameter("agregadoId", agregadoId)
                .setParameter("inicio", janelaMes.inicio())
                .setParameter("fimExclusivo", janelaMes.fimExclusivo())
                .getResultList();

        BigDecimal receitasMes = BigDecimal.ZERO;
        BigDecimal gastoVariavelAteHoje = BigDecimal.ZERO;
        BigDecimal gastoUnicoMes = BigDecimal.ZERO;

        for (Transacao t : candidatas) {
            YearMonth ref = periodoHelper.mesReferencia(t.getDataTransacao(), t.getTipoMovimento());
            if (!ref.equals(mesAtual)) continue;

            if ("RECEITA".equalsIgnoreCase(t.getTipoMovimento())) {
                receitasMes = receitasMes.add(t.getValor());
            } else if ("DESPESA".equalsIgnoreCase(t.getTipoMovimento())) {
                LocalDate dataTx = t.getDataTransacao().atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate();
                if (dataTx.isAfter(hoje)) continue;

                BigDecimal abs = t.getValor().abs();
                boolean ehUnico = t.getEtiquetas() != null
                        && java.util.Arrays.stream(t.getEtiquetas().split(","))
                        .map(s -> s.trim().toLowerCase(java.util.Locale.ROOT))
                        .anyMatch("unico"::equals);

                if (ehUnico) {
                    gastoUnicoMes = gastoUnicoMes.add(abs);
                } else {
                    gastoVariavelAteHoje = gastoVariavelAteHoje.add(abs);
                }
            }
        }

        List<DespesaFixaDto> aPagarAteFimMes = despesaFixaService
                .listarPorPagarNoMes(agregadoId, mesAtual.getYear(), mesAtual.getMonthValue());

        BigDecimal fixasPorPagarMes = aPagarAteFimMes.stream()
                .map(d -> d.valor() != null ? d.valor().abs() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal contribuicaoCofresMes = BigDecimal.ZERO;
        BigDecimal rendimentoPrevistoMes = receitasMes;

        BigDecimal restante = rendimentoPrevistoMes
                .subtract(gastoVariavelAteHoje)
                .subtract(fixasPorPagarMes)
                .subtract(contribuicaoCofresMes);

        int diasRestantes = Math.max(1, (int) ChronoUnit.DAYS.between(hoje, mesAtual.atEndOfMonth()) + 1);
        BigDecimal porDia = restante.divide(BigDecimal.valueOf(diasRestantes), 2, RoundingMode.HALF_UP);

        String estadoRitmo;
        if (restante.compareTo(BigDecimal.ZERO) <= 0 || porDia.compareTo(BigDecimal.ZERO) <= 0) {
            estadoRitmo = "VERMELHO";
        } else if (porDia.compareTo(new BigDecimal("25.00")) < 0) {
            estadoRitmo = "AMARELO";
        } else {
            estadoRitmo = "VERDE";
        }

        return new DashboardRestanteDto(
                mesAtual.getYear(),
                mesAtual.getMonthValue(),
                rendimentoPrevistoMes,
                gastoVariavelAteHoje,
                gastoUnicoMes,
                fixasPorPagarMes,
                contribuicaoCofresMes,
                restante,
                porDia,
                diasRestantes,
                estadoRitmo,
                aPagarAteFimMes
        );
    }

    @Transactional(readOnly = true)
    public GastoCategoriaGraficoDto gastosPorCategoria(UtilizadorAutenticado user, int ano, Integer mes) {
        Long agregadoId = user.agregadoId();
        var janela = (mes != null)
                ? periodoHelper.janelaAmplaMes(ano, mes)
                : periodoHelper.janelaAmplaAno(ano);

        List<Transacao> candidatas = em.createQuery(
                        "SELECT t FROM Transacao t LEFT JOIN FETCH t.categoria c " +
                                "WHERE t.agregado.id = :agregadoId " +
                                "AND t.tipoMovimento = 'DESPESA' " +
                                "AND t.dataTransacao >= :inicio AND t.dataTransacao < :fimExclusivo", Transacao.class)
                .setParameter("agregadoId", agregadoId)
                .setParameter("inicio", janela.inicio())
                .setParameter("fimExclusivo", janela.fimExclusivo())
                .getResultList();

        YearMonth mesAlvo = (mes != null) ? YearMonth.of(ano, mes) : null;

        Map<Long, GastoCategoriaGraficoDto.ItemCategoriaGrafico> acumulado = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;

        for (Transacao t : candidatas) {
            YearMonth ref = periodoHelper.mesReferencia(t.getDataTransacao(), t.getTipoMovimento());
            boolean pertence = (mesAlvo != null) ? ref.equals(mesAlvo) : (ref.getYear() == ano);
            if (!pertence) continue;

            Long catId = t.getCategoria() != null ? t.getCategoria().getId() : 0L;
            String catNome = t.getCategoria() != null ? t.getCategoria().getNome() : "Sem categoria";
            String catCor = t.getCategoria() != null ? t.getCategoria().getCorHex() : "#94a3b8";
            BigDecimal valor = t.getValor().abs();

            total = total.add(valor);
            acumulado.compute(catId, (k, atual) -> {
                BigDecimal novoValor = (atual != null ? atual.valor() : BigDecimal.ZERO).add(valor);
                return new GastoCategoriaGraficoDto.ItemCategoriaGrafico(catId, catNome, catCor, novoValor, 0.0);
            });
        }

        BigDecimal totalFinal = total;
        List<GastoCategoriaGraficoDto.ItemCategoriaGrafico> itens = acumulado.values().stream()
                .map(item -> {
                    double pct = totalFinal.compareTo(BigDecimal.ZERO) > 0
                            ? item.valor().multiply(BigDecimal.valueOf(100))
                            .divide(totalFinal, 1, RoundingMode.HALF_UP)
                            .doubleValue()
                            : 0.0;
                    return new GastoCategoriaGraficoDto.ItemCategoriaGrafico(
                            item.categoriaId(),
                            item.nome(),
                            item.corHex(),
                            item.valor(),
                            pct
                    );
                })
                .sorted((a, b) -> b.valor().compareTo(a.valor()))
                .toList();

        return new GastoCategoriaGraficoDto(ano, mes, totalFinal, itens);
    }
}