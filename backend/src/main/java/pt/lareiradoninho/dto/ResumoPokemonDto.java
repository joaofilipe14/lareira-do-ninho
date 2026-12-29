package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.util.List;

public record ResumoPokemonDto(
        BigDecimal valorTotalEstimado,
        long totalExemplares,
        long cartasUnicasRegistadas,
        List<ColecaoPokemonDto> colecoes
) {}