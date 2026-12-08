package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.util.List;

public record GastoCategoriaGraficoDto(
        int ano,
        Integer mes,
        BigDecimal total,
        List<ItemCategoriaGrafico> categorias
) {
    public record ItemCategoriaGrafico(
            Long categoriaId,
            String nome,
            String corHex,
            BigDecimal valor,
            double percentagem
    ) {}
}