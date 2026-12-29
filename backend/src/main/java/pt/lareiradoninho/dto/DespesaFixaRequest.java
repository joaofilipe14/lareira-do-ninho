package pt.lareiradoninho.dto;

import java.math.BigDecimal;

public record DespesaFixaRequest(
        Long contaId,
        Long categoriaId,
        String descricao,
        BigDecimal valor,
        Integer diaPrevisto,
        String meses,
        Boolean ativa
) {}