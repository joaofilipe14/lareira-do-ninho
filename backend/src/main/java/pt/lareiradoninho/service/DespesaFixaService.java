package pt.lareiradoninho.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.lareiradoninho.domain.DespesaFixa;
import pt.lareiradoninho.domain.Transacao;
import pt.lareiradoninho.dto.DespesaFixaDto;
import pt.lareiradoninho.dto.DespesaFixaRequest;
import pt.lareiradoninho.repository.DespesaFixaRepository;
import pt.lareiradoninho.repository.TransacaoRepository;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DespesaFixaService {

    private static final BigDecimal TOLERANCIA_VALOR = new BigDecimal("0.50");

    private final DespesaFixaRepository despesaFixaRepository;
    private final TransacaoRepository transacaoRepository;
    private final PeriodoFinanceiroHelper periodoFinanceiroHelper;

    public DespesaFixaService(
            DespesaFixaRepository despesaFixaRepository,
            TransacaoRepository transacaoRepository,
            PeriodoFinanceiroHelper periodoFinanceiroHelper
    ) {
        this.despesaFixaRepository = despesaFixaRepository;
        this.transacaoRepository = transacaoRepository;
        this.periodoFinanceiroHelper = periodoFinanceiroHelper;
    }

    @Transactional(readOnly = true)
    public List<DespesaFixaDto> listar(Long agregadoId, Integer ano, Integer mes) {
        YearMonth ym = resolverAnoMes(ano, mes);
        PeriodoFinanceiroHelper.JanelaBusca janela = periodoFinanceiroHelper.janelaAmplaMes(ym.getYear(), ym.getMonthValue());

        LocalDate inicioLocal = janela.inicio().atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate();
        LocalDate fimLocal = janela.fimExclusivo().minusNanos(1).atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate();

        List<Transacao> transacoesJanela = transacaoRepository
                .findByAgregadoIdAndDataTransacaoGreaterThanEqualAndDataTransacaoLessThanOrderByDataTransacaoDesc(
                        agregadoId,
                        janela.inicio(),
                        janela.fimExclusivo()
                );

        return despesaFixaRepository.findByAgregadoIdOrderByDiaPrevistoAscIdAsc(agregadoId)
                .stream()
                .map(df -> toDto(df, isPagaNoMes(df, inicioLocal, fimLocal, transacoesJanela)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DespesaFixaDto> listarPorPagarNoMes(Long agregadoId, int ano, int mes) {
        return listar(agregadoId, ano, mes).stream()
                .filter(dto -> Boolean.TRUE.equals(dto.ativa()))
                .filter(dto -> aplicaAoMes(dto.meses(), mes))
                .filter(dto -> !dto.pagaNoPeriodo())
                .toList();
    }

    @Transactional
    public DespesaFixaDto criar(Long agregadoId, DespesaFixaRequest req) {
        validarRequest(req);

        DespesaFixa df = new DespesaFixa();
        df.setAgregadoId(agregadoId);
        aplicarCampos(df, req);
        if (req.ativa() == null) {
            df.setAtiva(true);
        }

        DespesaFixa guardada = despesaFixaRepository.save(df);
        YearMonth ym = YearMonth.now(PeriodoFinanceiroHelper.LISBOA);
        return listar(agregadoId, ym.getYear(), ym.getMonthValue()).stream()
                .filter(d -> d.id().equals(guardada.getId()))
                .findFirst()
                .orElseGet(() -> toDto(guardada, false));
    }

    @Transactional
    public DespesaFixaDto atualizar(Long agregadoId, Long id, DespesaFixaRequest req) {
        validarRequest(req);

        DespesaFixa df = despesaFixaRepository.findByIdAndAgregadoId(id, agregadoId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa fixa não encontrada."));

        aplicarCampos(df, req);
        DespesaFixa guardada = despesaFixaRepository.save(df);
        YearMonth ym = YearMonth.now(PeriodoFinanceiroHelper.LISBOA);
        return listar(agregadoId, ym.getYear(), ym.getMonthValue()).stream()
                .filter(d -> d.id().equals(guardada.getId()))
                .findFirst()
                .orElseGet(() -> toDto(guardada, false));
    }

    @Transactional
    public DespesaFixaDto marcarPaga(Long agregadoId, Long id, LocalDate dataPagamento) {
        DespesaFixa df = despesaFixaRepository.findByIdAndAgregadoId(id, agregadoId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa fixa não encontrada."));

        df.setDataUltimoPagamento(dataPagamento != null ? dataPagamento : LocalDate.now(PeriodoFinanceiroHelper.LISBOA));
        DespesaFixa guardada = despesaFixaRepository.save(df);
        return toDto(guardada, true);
    }

    @Transactional
    public void eliminar(Long agregadoId, Long id) {
        DespesaFixa df = despesaFixaRepository.findByIdAndAgregadoId(id, agregadoId)
                .orElseThrow(() -> new IllegalArgumentException("Despesa fixa não encontrada."));
        despesaFixaRepository.delete(df);
    }

    public boolean aplicaAoMes(String mesesCsv, int mes) {
        if (mesesCsv == null || mesesCsv.isBlank()) {
            return true;
        }
        Set<Integer> mesesValidos = Arrays.stream(mesesCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::parseInt)
                .collect(Collectors.toSet());
        return mesesValidos.contains(mes);
    }

    public boolean isPagaNoMes(DespesaFixa df, LocalDate inicioLocal, LocalDate fimLocal, List<Transacao> transacoesJanela) {
        LocalDate ultimoPag = df.getDataUltimoPagamento();
        if (ultimoPag != null && !ultimoPag.isBefore(inicioLocal) && !ultimoPag.isAfter(fimLocal)) {
            return true;
        }

        String descFixa = normalizarTexto(df.getDescricao());
        BigDecimal valorFixa = df.getValor() != null ? df.getValor().abs() : null;

        for (Transacao t : transacoesJanela) {
            if (!"DESPESA".equalsIgnoreCase(t.getTipoMovimento())) {
                continue;
            }
            String descTx = normalizarTexto(t.getDescricao());
            boolean matchDescricao = !descFixa.isEmpty() && !descTx.isEmpty()
                    && (descTx.contains(descFixa) || descFixa.contains(descTx));

            BigDecimal valorTx = t.getValor() != null ? t.getValor().abs() : null;
            boolean matchValor = valorFixa != null && valorTx != null
                    && valorTx.subtract(valorFixa).abs().compareTo(TOLERANCIA_VALOR) <= 0;

            if (matchDescricao || matchValor) {
                return true;
            }
        }
        return false;
    }

    private YearMonth resolverAnoMes(Integer ano, Integer mes) {
        YearMonth atual = YearMonth.now(PeriodoFinanceiroHelper.LISBOA);
        int anoResolvido = ano != null ? ano : atual.getYear();
        int mesResolvido = mes != null ? mes : atual.getMonthValue();
        return YearMonth.of(anoResolvido, mesResolvido);
    }

    private String normalizarTexto(String texto) {
        if (texto == null) {
            return "";
        }
        String semAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return semAcentos.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").trim().replaceAll("\\s+", " ");
    }

    private void aplicarCampos(DespesaFixa df, DespesaFixaRequest req) {
        df.setContaId(req.contaId());
        df.setCategoriaId(req.categoriaId());
        df.setDescricao(req.descricao().trim());
        df.setValor(req.valor());
        df.setDiaPrevisto(req.diaPrevisto() != null ? req.diaPrevisto() : 1);
        df.setMeses(normalizarMeses(req.meses()));
        if (req.ativa() != null) {
            df.setAtiva(req.ativa());
        }
    }

    private String normalizarMeses(String meses) {
        if (meses == null || meses.isBlank()) {
            return null;
        }
        return Arrays.stream(meses.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Integer::parseInt)
                .filter(m -> m >= 1 && m <= 12)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private void validarRequest(DespesaFixaRequest req) {
        if (req == null || req.descricao() == null || req.descricao().isBlank()) {
            throw new IllegalArgumentException("A descrição da despesa fixa é obrigatória.");
        }
        if (req.valor() == null || req.valor().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("O valor da despesa fixa deve ser positivo.");
        }
        if (req.diaPrevisto() != null && (req.diaPrevisto() < 1 || req.diaPrevisto() > 31)) {
            throw new IllegalArgumentException("O dia previsto deve estar entre 1 e 31.");
        }
    }

    private DespesaFixaDto toDto(DespesaFixa df, boolean pagaNoPeriodo) {
        return new DespesaFixaDto(
                df.getId(),
                df.getContaId(),
                df.getCategoriaId(),
                df.getDescricao(),
                df.getValor(),
                df.getDiaPrevisto(),
                df.getMeses(),
                df.getDataUltimoPagamento(),
                df.getAtiva(),
                pagaNoPeriodo
        );
    }
}