package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record AtualizarOrcamentoRequest(
        BigDecimal limiteMensal,
        Boolean ignorarAlertasDesvio
) {}