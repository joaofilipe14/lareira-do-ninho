package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record ColecaoPokemonDto(
        Long id,
        String nome,
        String codigo,
        Integer ano,
        Integer totalCartas,
        String imagemUrl,
        long cartasUnicasPossuidas,
        long totalExemplares,
        BigDecimal valorEstimado,
        double percentagemConclusao
) {}