package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AtualizarSaldoRequest(
        BigDecimal novoSaldo,
        LocalDate dataSaldo,
        String motivo,
        Boolean registarAjusteComoTransferencia,
        Long contaOrigemOuDestinoId
) {}