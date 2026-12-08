package pt.lareiradoninho.dto;

public record AlterarCategoriaTransacaoRequest(
        Long categoriaId,
        String tipoMovimento, // opcional: ex. manter ou ajustar RECEITA / DESPESA / TRANSFERENCIA
        String etiquetas
) {}