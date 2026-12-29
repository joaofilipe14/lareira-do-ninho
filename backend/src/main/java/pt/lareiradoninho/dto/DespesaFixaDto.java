package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DespesaFixaDto(
        Long id,
        Long contaId,
        Long categoriaId,
        String descricao,
        BigDecimal valor,
        Integer diaPrevisto,
        String meses,
        LocalDate dataUltimoPagamento,
        Boolean ativa,
        boolean pagaNoPeriodo
) {}