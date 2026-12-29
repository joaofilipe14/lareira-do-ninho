package pt.lareiradoninho.dto;

public record ColecaoPokemonRequest(
        String nome,
        String codigo,
        Integer ano,
        Integer totalCartas,
        String imagemUrl
) {}