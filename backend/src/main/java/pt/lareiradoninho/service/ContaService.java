package pt.lareiradoninho.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.*;
import pt.lareiradoninho.dto.*;
import pt.lareiradoninho.repository.*;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ContaService {

    private static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");

    private final ContaRepository contaRepository;
    private final AgregadoRepository agregadoRepository;
    private final UtilizadorRepository utilizadorRepository;
    private final TransacaoRepository transacaoRepository;

    @Transactional(readOnly = true)
    public List<ContaDetalheDto> listar(UtilizadorAutenticado user) {
        return contaRepository.findByAgregadoIdWithDono(user.agregadoId()).stream()
                .filter(Conta::getAtiva)
                .filter(c -> estaVisivelPara(c, user.id(), LocalDate.now(LISBOA)))
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public ContaDetalheDto criar(ContaCriarRequest req, UtilizadorAutenticado user) {
        if (req.nome() == null || req.nome().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O nome da conta é obrigatório.");
        }

        Agregado agregado = agregadoRepository.getReferenceById(user.agregadoId());
        Utilizador dono = utilizadorRepository.getReferenceById(user.id());

        String origem = (req.origem() == null || req.origem().isBlank())
                ? "MANUAL"
                : req.origem().trim().toUpperCase();

        boolean conjunta = Boolean.TRUE.equals(req.eConjunta());
        BigDecimal saldo = req.saldoInicial() != null ? req.saldoInicial() : BigDecimal.ZERO;

        LocalDate dataRef = req.dataSaldo() != null ? req.dataSaldo() : LocalDate.now(LISBOA);
        OffsetDateTime dataSaldo = "MANUAL".equals(origem)
                ? dataRef.atStartOfDay(LISBOA).toOffsetDateTime()
                : null;

        String visibilidade = (req.visibilidade() == null || req.visibilidade().isBlank())
                ? "PARTILHADO"
                : req.visibilidade().trim().toUpperCase();

        Conta conta = Conta.builder()
                .agregado(agregado)
                .dono(conjunta ? null : dono)
                .nome(req.nome().trim())
                .banco(req.banco() != null && !req.banco().isBlank() ? req.banco().trim().toUpperCase() : "OUTRO")
                .tipo(req.tipo() != null && !req.tipo().isBlank() ? req.tipo().trim().toUpperCase() : "POUPANCA")
                .origem(origem)
                .eConjunta(conjunta)
                .saldoAtual(saldo)
                .dataSaldoManual(dataSaldo)
                .visibilidade(visibilidade)
                .visivelApos(req.visivelApos())
                .ativa(true)
                .build();

        return toDto(contaRepository.save(conta));
    }

    @Transactional
    public ContaDetalheDto atualizarSaldoManual(Long contaId, AtualizarSaldoRequest req, UtilizadorAutenticado user) {
        if (req.novoSaldo() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O novo saldo é obrigatório.");
        }

        Conta conta = contaRepository.findByIdAndAgregadoId(contaId, user.agregadoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conta não encontrada."));

        BigDecimal saldoAnterior = conta.getSaldoAtual() != null ? conta.getSaldoAtual() : BigDecimal.ZERO;
        BigDecimal novoSaldo = req.novoSaldo();
        BigDecimal diferenca = novoSaldo.subtract(saldoAnterior);

        LocalDate dataRef = req.dataSaldo() != null ? req.dataSaldo() : LocalDate.now(LISBOA);
        OffsetDateTime instante = dataRef.atStartOfDay(LISBOA).toOffsetDateTime();

        conta.setSaldoAtual(novoSaldo);
        conta.setOrigem("MANUAL");
        conta.setDataSaldoManual(instante);
        contaRepository.save(conta);

        // Opcional: regista uma TRANSFERENCIA interna para manter histórico sem alterar receitas/despesas
        if (Boolean.TRUE.equals(req.registarAjusteComoTransferencia()) && diferenca.compareTo(BigDecimal.ZERO) != 0) {
            Utilizador pagador = utilizadorRepository.getReferenceById(user.id());
            Conta outraConta = null;
            if (req.contaOrigemOuDestinoId() != null) {
                outraConta = contaRepository.findByIdAndAgregadoId(req.contaOrigemOuDestinoId(), user.agregadoId())
                        .orElse(null);
            }

            String desc = (req.motivo() != null && !req.motivo().isBlank())
                    ? req.motivo().trim()
                    : "Atualização manual de saldo (" + conta.getNome() + ")";

            Transacao transf = Transacao.builder()
                    .agregado(conta.getAgregado())
                    .conta(diferenca.signum() >= 0 && outraConta != null ? outraConta : conta)
                    .contaDestino(diferenca.signum() >= 0 && outraConta != null ? conta : (diferenca.signum() < 0 ? outraConta : null))
                    .pagador(pagador)
                    .tipoMovimento("TRANSFERENCIA")
                    .valor(diferenca.abs())
                    .descricao(desc)
                    .dataTransacao(instante)
                    .ePartilhado(Boolean.TRUE.equals(conta.getEConjunta()))
                    .visibilidade(conta.getVisibilidade())
                    .visivelApos(conta.getVisivelApos())
                    .build();

            transacaoRepository.save(transf);
        }

        return toDto(conta);
    }

    private boolean estaVisivelPara(Conta conta, Long userId, LocalDate hoje) {
        String vis = conta.getVisibilidade() == null ? "PARTILHADO" : conta.getVisibilidade().toUpperCase();
        boolean eDono = conta.getDono() != null && conta.getDono().getId().equals(userId);

        return switch (vis) {
            case "OCULTA" -> eDono;
            case "OCULTA_ATE_DATA" -> eDono || (conta.getVisivelApos() != null && !hoje.isBefore(conta.getVisivelApos()));
            default -> true; // PARTILHADO e SO_SALDO aparecem na lista de contas
        };
    }

    private ContaDetalheDto toDto(Conta c) {
        return new ContaDetalheDto(
                c.getId(),
                c.getNome(),
                c.getBanco(),
                c.getTipo(),
                c.getOrigem(),
                Boolean.TRUE.equals(c.getEConjunta()),
                c.getDono() != null ? c.getDono().getNome() : "Conjunta",
                c.getSaldoAtual(),
                c.getDataSaldoManual(),
                c.getVisibilidade(),
                c.getVisivelApos()
        );
    }
}