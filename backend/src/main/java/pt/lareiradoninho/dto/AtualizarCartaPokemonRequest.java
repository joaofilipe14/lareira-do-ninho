package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record AtualizarCartaPokemonRequest(
        Integer quantidade,
        BigDecimal precoMedio,
        String estado,
        String raridade,
        String idioma,
        String variante,
        String imagemUrl,
        String notas
) {}