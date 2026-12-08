package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransacaoItemDto(
        Long id,
        LocalDate data,
        String descricao,
        BigDecimal valor,
        String tipoMovimento,
        Long contaId,
        String contaNome,
        Long categoriaId,
        String categoriaNome,
        String categoriaCor,
        String pagadorNome,
        boolean ePartilhado,
        String etiquetas
) {}