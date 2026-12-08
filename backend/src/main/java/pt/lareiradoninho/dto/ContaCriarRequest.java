package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContaCriarRequest(
        String nome,
        String banco,
        String tipo,
        String origem,
        Boolean eConjunta,
        BigDecimal saldoInicial,
        LocalDate dataSaldo,
        String visibilidade,
        LocalDate visivelApos
) {}