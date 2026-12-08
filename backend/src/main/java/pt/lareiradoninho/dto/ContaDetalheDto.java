package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ContaDetalheDto(
        Long id,
        String nome,
        String banco,
        String tipo,
        String origem,
        Boolean eConjunta,
        String donoNome,
        BigDecimal saldoAtual,
        OffsetDateTime dataSaldoManual,
        String visibilidade,
        LocalDate visivelApos
) {}