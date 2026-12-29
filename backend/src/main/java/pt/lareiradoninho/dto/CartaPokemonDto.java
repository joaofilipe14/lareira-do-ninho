package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CartaPokemonDto(
        Long id,
        Long colecaoId,
        String colecaoNome,
        String numeroCarta,
        String nome,
        String raridade,
        String idioma,
        String estado,
        String variante,
        Integer quantidade,
        BigDecimal precoMedio,
        BigDecimal valorTotal,
        OffsetDateTime dataAtualizacaoPreco,
        String imagemUrl,
        String notas
) {}