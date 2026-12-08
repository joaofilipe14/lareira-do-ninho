package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.util.List;

public record DividirTransacaoRequest(
        List<ParcelaDivisao> parcelas
) {
    public record ParcelaDivisao(
            Long categoriaId,
            String tipoMovimento, // opcional: se nulo/vazio, herda do movimento original ou usa DESPESA/RECEITA conforme sinal
            BigDecimal valor,
            String descricao,
            String etiquetas
    ) {}
}