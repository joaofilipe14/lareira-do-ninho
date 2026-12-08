package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record OrcamentoCategoriaDto(
        Long categoriaId,
        String nome,
        String corHex,
        BigDecimal limiteMensal,
        BigDecimal gastoMes,
        BigDecimal restante,
        double percentagemUsada,
        boolean ultrapassado,
        boolean ignorarAlertasDesvio
) {}