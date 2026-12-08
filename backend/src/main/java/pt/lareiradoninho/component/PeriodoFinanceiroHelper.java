package pt.lareiradoninho.service;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

@Component
public class PeriodoFinanceiroHelper {

    public static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");
    public static final int DIA_CORTE_RECEITA_PROXIMO_MES = 20;

    public YearMonth mesReferencia(LocalDate data, String tipoMovimento) {
        YearMonth ym = YearMonth.from(data);
        if ("RECEITA".equalsIgnoreCase(tipoMovimento) && data.getDayOfMonth() >= DIA_CORTE_RECEITA_PROXIMO_MES) {
            return ym.plusMonths(1);
        }
        return ym;
    }

    public YearMonth mesReferencia(OffsetDateTime dataTransacao, String tipoMovimento) {
        LocalDate dataLocal = dataTransacao.atZoneSameInstant(LISBOA).toLocalDate();
        return mesReferencia(dataLocal, tipoMovimento);
    }

    public JanelaBusca janelaAmplaMes(int ano, int mes) {
        YearMonth alvo = YearMonth.of(ano, mes);
        YearMonth anterior = alvo.minusMonths(1);
        OffsetDateTime inicio = anterior.atDay(DIA_CORTE_RECEITA_PROXIMO_MES)
                .atStartOfDay(LISBOA)
                .toOffsetDateTime();
        OffsetDateTime fimExclusivo = alvo.plusMonths(1)
                .atDay(1)
                .atStartOfDay(LISBOA)
                .toOffsetDateTime();
        return new JanelaBusca(inicio, fimExclusivo);
    }

    public JanelaBusca janelaAmplaAno(int ano) {
        OffsetDateTime inicio = LocalDate.of(ano - 1, 12, DIA_CORTE_RECEITA_PROXIMO_MES)
                .atStartOfDay(LISBOA)
                .toOffsetDateTime();
        OffsetDateTime fimExclusivo = LocalDate.of(ano, 12, DIA_CORTE_RECEITA_PROXIMO_MES)
                .atStartOfDay(LISBOA)
                .toOffsetDateTime();
        return new JanelaBusca(inicio, fimExclusivo);
    }

    public record JanelaBusca(OffsetDateTime inicio, OffsetDateTime fimExclusivo) {}
}