package pt.lareiradoninho.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.Categoria;
import pt.lareiradoninho.domain.Transacao;
import pt.lareiradoninho.dto.AlterarCategoriaTransacaoRequest;
import pt.lareiradoninho.dto.DividirTransacaoRequest;
import pt.lareiradoninho.dto.TransacaoItemDto;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransacaoService {

    private final PeriodoFinanceiroHelper periodoHelper;

    @PersistenceContext
    private final EntityManager em;

    @Transactional(readOnly = true)
    public List<TransacaoItemDto> listar(
            UtilizadorAutenticado user,
            Integer ano,
            Integer mes,
            Long contaId,
            Long categoriaId,
            String tipoMovimento,
            String pesquisa
    ) {
        StringBuilder jpql = new StringBuilder(
                "SELECT t FROM Transacao t " +
                        "JOIN FETCH t.conta c " +
                        "LEFT JOIN FETCH t.categoria cat " +
                        "LEFT JOIN FETCH t.pagador p " +
                        "WHERE t.agregado.id = :agregadoId "
        );

        boolean filtrarPorPeriodo = (ano != null);
        if (filtrarPorPeriodo) {
            jpql.append("AND t.dataTransacao >= :inicioJanela AND t.dataTransacao < :fimJanela ");
        }
        if (contaId != null) {
            jpql.append("AND c.id = :contaId ");
        }
        if (categoriaId != null) {
            jpql.append("AND cat.id = :categoriaId ");
        }
        if (tipoMovimento != null && !tipoMovimento.isBlank() && !"TODOS".equalsIgnoreCase(tipoMovimento)) {
            jpql.append("AND t.tipoMovimento = :tipoMovimento ");
        }
        if (pesquisa != null && !pesquisa.isBlank()) {
            jpql.append("AND LOWER(t.descricao) LIKE :pesquisa ");
        }

        jpql.append("ORDER BY t.dataTransacao DESC, t.id DESC");

        var query = em.createQuery(jpql.toString(), Transacao.class)
                .setParameter("agregadoId", user.agregadoId())
                .setMaxResults(filtrarPorPeriodo ? 1000 : 300);

        if (filtrarPorPeriodo) {
            var janela = (mes != null)
                    ? periodoHelper.janelaAmplaMes(ano, mes)
                    : periodoHelper.janelaAmplaAno(ano);
            query.setParameter("inicioJanela", janela.inicio());
            query.setParameter("fimJanela", janela.fimExclusivo());
        }
        if (contaId != null) {
            query.setParameter("contaId", contaId);
        }
        if (categoriaId != null) {
            query.setParameter("categoriaId", categoriaId);
        }
        if (tipoMovimento != null && !tipoMovimento.isBlank() && !"TODOS".equalsIgnoreCase(tipoMovimento)) {
            query.setParameter("tipoMovimento", tipoMovimento.trim().toUpperCase());
        }
        if (pesquisa != null && !pesquisa.isBlank()) {
            query.setParameter("pesquisa", "%" + pesquisa.trim().toLowerCase() + "%");
        }

        YearMonth mesAlvo = (ano != null && mes != null) ? YearMonth.of(ano, mes) : null;

        return query.getResultList().stream()
                .filter(t -> {
                    if (!filtrarPorPeriodo) return true;
                    YearMonth ref = periodoHelper.mesReferencia(t.getDataTransacao(), t.getTipoMovimento());
                    return (mesAlvo != null) ? ref.equals(mesAlvo) : (ref.getYear() == ano);
                })
                .limit(300)
                .map(t -> new TransacaoItemDto(
                        t.getId(),
                        t.getDataTransacao().atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate(),
                        t.getDescricao(),
                        t.getValor(),
                        t.getTipoMovimento(),
                        t.getConta().getId(),
                        t.getConta().getNome(),
                        t.getCategoria() != null ? t.getCategoria().getId() : null,
                        t.getCategoria() != null ? t.getCategoria().getNome() : "Sem categoria",
                        t.getCategoria() != null ? t.getCategoria().getCorHex() : "#94a3b8",
                        t.getPagador() != null ? t.getPagador().getNome() : "—",
                        Boolean.TRUE.equals(t.getEPartilhado()),
                        t.getEtiquetas()
                ))
                .toList();
    }

    @Transactional
    public List<TransacaoItemDto> dividir(Long transacaoId, DividirTransacaoRequest req, UtilizadorAutenticado user) {
        if (req == null || req.parcelas() == null || req.parcelas().size() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica pelo menos 2 parcelas para dividir o movimento.");
        }

        Transacao original = em.createQuery(
                        "SELECT t FROM Transacao t JOIN FETCH t.conta c WHERE t.id = :id AND t.agregado.id = :agregadoId",
                        Transacao.class)
                .setParameter("id", transacaoId)
                .setParameter("agregadoId", user.agregadoId())
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Movimento não encontrado."));

        BigDecimal somaParcelas = BigDecimal.ZERO;
        for (var p : req.parcelas()) {
            if (p.valor() == null || p.valor().compareTo(BigDecimal.ZERO) == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada parcela deve ter um valor diferente de zero.");
            }
            if (original.getValor().signum() != p.valor().signum()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Todas as parcelas devem ter o mesmo sinal do movimento original (" + original.getValor() + ")."
                );
            }
            somaParcelas = somaParcelas.add(p.valor());
        }

        if (somaParcelas.compareTo(original.getValor()) != 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A soma das parcelas (" + somaParcelas + ") não corresponde ao valor original (" + original.getValor() + ")."
            );
        }

        String hashOriginal = original.getHashImportacao();

        List<Transacao> novas = new java.util.ArrayList<>();
        for (int i = 0; i < req.parcelas().size(); i++) {
            var p = req.parcelas().get(i);

            Categoria cat = null;
            if (p.categoriaId() != null) {
                cat = em.createQuery(
                                "SELECT c FROM Categoria c WHERE c.id = :catId AND (c.agregado IS NULL OR c.agregado.id = :agregadoId)",
                                Categoria.class)
                        .setParameter("catId", p.categoriaId())
                        .setParameter("agregadoId", user.agregadoId())
                        .getResultStream()
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoria não encontrada: " + p.categoriaId()));
            }

            String tipo = (p.tipoMovimento() != null && !p.tipoMovimento().isBlank())
                    ? p.tipoMovimento().trim().toUpperCase()
                    : original.getTipoMovimento();

            String desc = (p.descricao() != null && !p.descricao().isBlank())
                    ? p.descricao().trim()
                    : original.getDescricao() + " (parte " + (i + 1) + "/" + req.parcelas().size() + ")";

            String etiquetas = (p.etiquetas() != null)
                    ? (p.etiquetas().trim().isEmpty() ? null : p.etiquetas().trim())
                    : original.getEtiquetas();

            String sufixo = "#split" + (i + 1);
            String hashParcela = construirHashSplit(hashOriginal, original.getId(), sufixo);

            Transacao parcela = Transacao.builder()
                    .agregado(original.getAgregado())
                    .conta(original.getConta())
                    .contaDestino(original.getContaDestino())
                    .categoria(cat)
                    .pagador(original.getPagador())
                    .tipoMovimento(tipo)
                    .valor(p.valor())
                    .descricao(desc)
                    .dataTransacao(original.getDataTransacao())
                    .ePartilhado(original.getEPartilhado())
                    .visibilidade(original.getVisibilidade())
                    .visivelApos(original.getVisivelApos())
                    .etiquetas(etiquetas)
                    .hashImportacao(hashParcela)
                    .build();

            em.persist(parcela);
            novas.add(parcela);
        }

        em.remove(original);
        em.flush();

        return novas.stream()
                .map(t -> new TransacaoItemDto(
                        t.getId(),
                        t.getDataTransacao().atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate(),
                        t.getDescricao(),
                        t.getValor(),
                        t.getTipoMovimento(),
                        t.getConta().getId(),
                        t.getConta().getNome(),
                        t.getCategoria() != null ? t.getCategoria().getId() : null,
                        t.getCategoria() != null ? t.getCategoria().getNome() : "Sem categoria",
                        t.getCategoria() != null ? t.getCategoria().getCorHex() : "#94a3b8",
                        t.getPagador() != null ? t.getPagador().getNome() : "—",
                        Boolean.TRUE.equals(t.getEPartilhado()),
                        t.getEtiquetas()
                ))
                .toList();
    }

    private String construirHashSplit(String hashOriginal, Long transacaoId, String sufixo) {
        String base = (hashOriginal != null && !hashOriginal.isBlank())
                ? hashOriginal.trim()
                : "MANUAL-" + transacaoId;

        int maxBaseLen = Math.max(1, 64 - sufixo.length());
        if (base.length() > maxBaseLen) {
            base = base.substring(0, maxBaseLen);
        }
        return base + sufixo;
    }

    @Transactional
    public TransacaoItemDto alterarCategoria(Long transacaoId,
                                             AlterarCategoriaTransacaoRequest req,
                                             UtilizadorAutenticado user) {
        if (req == null || req.categoriaId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica uma categoria válida.");
        }

        Transacao transacao = em.createQuery(
                        "SELECT t FROM Transacao t " +
                                "JOIN FETCH t.conta c " +
                                "LEFT JOIN FETCH t.categoria cat " +
                                "LEFT JOIN FETCH t.pagador p " +
                                "WHERE t.id = :id AND t.agregado.id = :agregadoId",
                        Transacao.class)
                .setParameter("id", transacaoId)
                .setParameter("agregadoId", user.agregadoId())
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Movimento não encontrado."));

        Categoria novaCategoria = em.find(Categoria.class, req.categoriaId());
        if (novaCategoria == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoria não encontrada.");
        }

        transacao.setCategoria(novaCategoria);

        if (req.tipoMovimento() != null && !req.tipoMovimento().isBlank()) {
            transacao.setTipoMovimento(req.tipoMovimento().trim().toUpperCase());
        } else if (novaCategoria.getNome() != null
                && novaCategoria.getNome().toLowerCase().contains("transfer")) {
            transacao.setTipoMovimento("TRANSFERENCIA");
        }

        if (req.etiquetas() != null) {
            transacao.setEtiquetas(req.etiquetas().trim().isEmpty() ? null : req.etiquetas().trim());
        }

        em.merge(transacao);
        em.flush();

        return new TransacaoItemDto(
                transacao.getId(),
                transacao.getDataTransacao().atZoneSameInstant(PeriodoFinanceiroHelper.LISBOA).toLocalDate(),
                transacao.getDescricao(),
                transacao.getValor(),
                transacao.getTipoMovimento(),
                transacao.getConta().getId(),
                transacao.getConta().getNome(),
                transacao.getCategoria() != null ? transacao.getCategoria().getId() : null,
                transacao.getCategoria() != null ? transacao.getCategoria().getNome() : "Sem categoria",
                transacao.getCategoria() != null ? transacao.getCategoria().getCorHex() : "#94a3b8",
                transacao.getPagador() != null ? transacao.getPagador().getNome() : "—",
                Boolean.TRUE.equals(transacao.getEPartilhado()),
                transacao.getEtiquetas()
        );
    }
    }