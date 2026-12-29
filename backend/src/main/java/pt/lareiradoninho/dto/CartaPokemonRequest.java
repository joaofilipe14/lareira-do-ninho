package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record CartaPokemonRequest(
        Long colecaoId,
        String numeroCarta,
        String nome,
        String raridade,
        String idioma,
        String estado,
        String variante,
        Integer quantidade,
        BigDecimal precoMedio,
        String imagemUrl,
        String notas
) {}