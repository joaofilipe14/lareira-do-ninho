package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardRestanteDto(
        int ano,
        int mes,
        BigDecimal rendimentoPrevistoMes,
        BigDecimal gastoVariavelAteHoje,
        BigDecimal gastoUnicoMes,
        BigDecimal fixasPorPagarMes,
        BigDecimal contribuicaoCofresMes,
        BigDecimal restante,
        BigDecimal porDia,
        int diasRestantesMes,
        String estadoRitmo,
        List<DespesaFixaDto> aPagarAteFimMes
) {}