package pt.lareiradoninho.dto;

import java.math.BigDecimal;
import java.util.List;

public record DashboardResumoDto(
        BigDecimal saldoTotal,
        BigDecimal receitasMes,
        BigDecimal despesasMes,
        BigDecimal poupancaEstimada,
        BigDecimal disponivelDiario, // "Quanto posso gastar hoje"
        int diasRestantesMes,
        List<ContaResumo> contas,
        List<UltimaTransacao> ultimasTransacoes
) {
    public record ContaResumo(Long id, String nome, String banco, String tipo, BigDecimal saldo, boolean eConjunta, String donoNome) {}
    public record UltimaTransacao(
            Long id,
            String descricao,
            BigDecimal valor,
            String tipo,
            String data,
            String categoria,
            String categoriaCor,
            String contaNome
    ) {}
}