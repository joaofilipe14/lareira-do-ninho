package pt.lareiradoninho.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.CartaPokemon;
import pt.lareiradoninho.domain.ColecaoPokemon;
import pt.lareiradoninho.dto.*;
import pt.lareiradoninho.repository.CartaPokemonRepository;
import pt.lareiradoninho.repository.ColecaoPokemonRepository;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ColecaoPokemonService {

    private static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");

    private final ColecaoPokemonRepository colecaoRepository;
    private final CartaPokemonRepository cartaRepository;

    @Transactional(readOnly = true)
    public ResumoPokemonDto obterResumo(UtilizadorAutenticado user) {
        Long agregadoId = user.agregadoId();
        List<ColecaoPokemon> colecoes = colecaoRepository.findByAgregadoIdOrderByAnoDescNomeAsc(agregadoId);
        List<CartaPokemon> cartas = cartaRepository.pesquisarPorAgregado(agregadoId, null);

        Map<Long, List<CartaPokemon>> porColecao = cartas.stream()
                .collect(Collectors.groupingBy(c -> c.getColecao().getId()));

        BigDecimal valorTotalEstimado = BigDecimal.ZERO;
        long totalExemplares = 0;

        List<ColecaoPokemonDto> colecoesDto = new ArrayList<>();
        for (ColecaoPokemon col : colecoes) {
            List<CartaPokemon> daCol = porColecao.getOrDefault(col.getId(), List.of());

            long unicasPossuidas = daCol.stream()
                    .filter(c -> c.getQuantidade() != null && c.getQuantidade() > 0)
                    .map(c -> {
                        String baseId = (c.getNumeroCarta() != null && !c.getNumeroCarta().isBlank())
                                ? c.getNumeroCarta().trim().toUpperCase(Locale.ROOT)
                                : c.getNome().trim().toUpperCase(Locale.ROOT);
                        String var = normalizarVarianteOpcional(c.getVariante());
                        return baseId + "#" + (var != null ? var : "STANDARD");
                    })
                    .distinct()
                    .count();

            long exemplaresCol = daCol.stream()
                    .mapToLong(c -> c.getQuantidade() != null ? c.getQuantidade() : 0)
                    .sum();

            BigDecimal valorCol = daCol.stream()
                    .map(this::valorTotalCarta)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            int totalSet = col.getTotalCartas() != null ? col.getTotalCartas() : 0;
            double pct = totalSet > 0
                    ? BigDecimal.valueOf(unicasPossuidas)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(totalSet), 1, RoundingMode.HALF_UP)
                    .min(BigDecimal.valueOf(100.0))
                    .doubleValue()
                    : 0.0;

            valorTotalEstimado = valorTotalEstimado.add(valorCol);
            totalExemplares += exemplaresCol;

            colecoesDto.add(new ColecaoPokemonDto(
                    col.getId(),
                    col.getNome(),
                    col.getCodigo(),
                    col.getAno(),
                    totalSet,
                    col.getImagemUrl(),
                    unicasPossuidas,
                    exemplaresCol,
                    valorCol,
                    pct
            ));
        }

        long cartasUnicasRegistadas = cartas.stream()
                .filter(c -> c.getQuantidade() != null && c.getQuantidade() > 0)
                .count();

        return new ResumoPokemonDto(
                valorTotalEstimado,
                totalExemplares,
                cartasUnicasRegistadas,
                colecoesDto
        );
    }

    @Transactional(readOnly = true)
    public List<ColecaoPokemonDto> listarColecoes(UtilizadorAutenticado user) {
        return obterResumo(user).colecoes();
    }

    @Transactional
    public ColecaoPokemonDto criarColecao(ColecaoPokemonRequest req, UtilizadorAutenticado user) {
        if (req == null || req.nome() == null || req.nome().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica o nome da coleção Pokémon.");
        }
        String nomeLimpo = req.nome().trim();
        if (colecaoRepository.existsByAgregadoIdAndNomeIgnoreCase(user.agregadoId(), nomeLimpo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe uma coleção com esse nome.");
        }

        ColecaoPokemon col = new ColecaoPokemon();
        col.setAgregadoId(user.agregadoId());
        col.setNome(nomeLimpo);
        col.setCodigo(req.codigo() != null && !req.codigo().isBlank() ? req.codigo().trim().toUpperCase(Locale.ROOT) : null);
        col.setAno(req.ano());
        col.setTotalCartas(req.totalCartas() != null && req.totalCartas() >= 0 ? req.totalCartas() : 0);
        col.setImagemUrl(req.imagemUrl() != null && !req.imagemUrl().isBlank() ? req.imagemUrl().trim() : null);

        ColecaoPokemon guardada = colecaoRepository.save(col);
        return new ColecaoPokemonDto(
                guardada.getId(),
                guardada.getNome(),
                guardada.getCodigo(),
                guardada.getAno(),
                guardada.getTotalCartas(),
                guardada.getImagemUrl(),
                0L,
                0L,
                BigDecimal.ZERO,
                0.0
        );
    }

    @Transactional(readOnly = true)
    public List<CartaPokemonDto> listarCartas(Long colecaoId,
                                              String pesquisa,
                                              String filtro,
                                              String variante,
                                              UtilizadorAutenticado user) {
        String termo = (pesquisa != null && !pesquisa.isBlank())
                ? pesquisa.trim().toLowerCase(Locale.ROOT)
                : null;
        String modo = (filtro != null && !filtro.isBlank())
                ? filtro.trim().toUpperCase(Locale.ROOT)
                : "TODAS";
        String varFiltro = normalizarVarianteOpcional(variante);

        return cartaRepository.pesquisarPorAgregado(user.agregadoId(), colecaoId).stream()
                .filter(c -> {
                    if (varFiltro == null) return true;
                    String atual = normalizarVarianteOpcional(c.getVariante());
                    return varFiltro.equals(atual != null ? atual : "STANDARD");
                })
                .filter(c -> {
                    if (termo == null) return true;
                    String nome = c.getNome() != null ? c.getNome().toLowerCase(Locale.ROOT) : "";
                    String num = c.getNumeroCarta() != null ? c.getNumeroCarta().toLowerCase(Locale.ROOT) : "";
                    String rar = c.getRaridade() != null ? c.getRaridade().toLowerCase(Locale.ROOT) : "";
                    String var = c.getVariante() != null ? c.getVariante().toLowerCase(Locale.ROOT) : "";
                    return nome.contains(termo) || num.contains(termo) || rar.contains(termo) || var.contains(termo);
                })
                .filter(c -> {
                    int qtd = c.getQuantidade() != null ? c.getQuantidade() : 0;
                    return switch (modo) {
                        case "FALTA" -> qtd == 0;
                        case "REPETIDAS" -> qtd > 1;
                        case "POSSUIDAS" -> qtd > 0;
                        default -> true;
                    };
                })
                .map(this::toCartaDto)
                .toList();
    }

    @Transactional
    public CartaPokemonDto criarCarta(CartaPokemonRequest req, UtilizadorAutenticado user) {
        if (req == null || req.colecaoId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seleciona uma coleção válida.");
        }
        if (req.nome() == null || req.nome().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica o nome da carta.");
        }

        ColecaoPokemon colecao = colecaoRepository.findByIdAndAgregadoId(req.colecaoId(), user.agregadoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Coleção não encontrada."));

        int qtd = req.quantidade() != null && req.quantidade() >= 0 ? req.quantidade() : 0;
        BigDecimal preco = req.precoMedio() != null && req.precoMedio().compareTo(BigDecimal.ZERO) >= 0
                ? req.precoMedio().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        String var = normalizarVarianteObrigatoria(req.variante());

        CartaPokemon carta = new CartaPokemon();
        carta.setAgregadoId(user.agregadoId());
        carta.setColecao(colecao);
        carta.setNumeroCarta(req.numeroCarta() != null && !req.numeroCarta().isBlank() ? req.numeroCarta().trim() : null);
        carta.setNome(req.nome().trim());
        carta.setRaridade(req.raridade() != null && !req.raridade().isBlank() ? req.raridade().trim() : null);
        carta.setIdioma(req.idioma() != null && !req.idioma().isBlank() ? req.idioma().trim().toUpperCase(Locale.ROOT) : "EN");
        carta.setEstado(req.estado() != null && !req.estado().isBlank() ? req.estado().trim().toUpperCase(Locale.ROOT) : "NM");
        carta.setVariante(var);
        carta.setQuantidade(qtd);
        carta.setPrecoMedio(preco);
        carta.setDataAtualizacaoPreco(OffsetDateTime.now(LISBOA));
        carta.setImagemUrl(req.imagemUrl() != null && !req.imagemUrl().isBlank() ? req.imagemUrl().trim() : null);
        carta.setNotas(req.notas() != null && !req.notas().isBlank() ? req.notas().trim() : null);

        return toCartaDto(cartaRepository.save(carta));
    }

    @Transactional
    public CartaPokemonDto atualizarCarta(Long cartaId, AtualizarCartaPokemonRequest req, UtilizadorAutenticado user) {
        if (req == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dados de atualização inválidos.");
        }

        CartaPokemon carta = cartaRepository.findByIdAndAgregadoId(cartaId, user.agregadoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Carta não encontrada."));

        if (req.quantidade() != null) {
            if (req.quantidade() < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A quantidade não pode ser negativa.");
            }
            carta.setQuantidade(req.quantidade());
        }

        if (req.precoMedio() != null) {
            if (req.precoMedio().compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O preço médio não pode ser negativo.");
            }
            BigDecimal novoPreco = req.precoMedio().setScale(2, RoundingMode.HALF_UP);
            if (carta.getPrecoMedio() == null || carta.getPrecoMedio().compareTo(novoPreco) != 0) {
                carta.setPrecoMedio(novoPreco);
                carta.setDataAtualizacaoPreco(OffsetDateTime.now(LISBOA));
            }
        }

        if (req.variante() != null && !req.variante().isBlank()) {
            carta.setVariante(normalizarVarianteObrigatoria(req.variante()));
        }
        if (req.estado() != null && !req.estado().isBlank()) {
            carta.setEstado(req.estado().trim().toUpperCase(Locale.ROOT));
        }
        if (req.raridade() != null) {
            carta.setRaridade(req.raridade().isBlank() ? null : req.raridade().trim());
        }
        if (req.idioma() != null && !req.idioma().isBlank()) {
            carta.setIdioma(req.idioma().trim().toUpperCase(Locale.ROOT));
        }
        if (req.imagemUrl() != null) {
            carta.setImagemUrl(req.imagemUrl().isBlank() ? null : req.imagemUrl().trim());
        }
        if (req.notas() != null) {
            carta.setNotas(req.notas().isBlank() ? null : req.notas().trim());
        }

        return toCartaDto(cartaRepository.save(carta));
    }

    @Transactional
    public void eliminarCarta(Long cartaId, UtilizadorAutenticado user) {
        CartaPokemon carta = cartaRepository.findByIdAndAgregadoId(cartaId, user.agregadoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Carta não encontrada."));
        cartaRepository.delete(carta);
    }

    private String normalizarVarianteOpcional(String variante) {
        if (variante == null || variante.isBlank() || "TODAS".equalsIgnoreCase(variante.trim())) {
            return null;
        }
        return normalizarVarianteObrigatoria(variante);
    }

    private String normalizarVarianteObrigatoria(String variante) {
        if (variante == null || variante.isBlank()) {
            return "STANDARD";
        }
        String limpo = variante.trim().toUpperCase(Locale.ROOT);
        if (!"STANDARD".equals(limpo) && !"PARALLEL".equals(limpo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variante inválida. Usa STANDARD ou PARALLEL.");
        }
        return limpo;
    }

    private BigDecimal valorTotalCarta(CartaPokemon c) {
        int qtd = c.getQuantidade() != null ? c.getQuantidade() : 0;
        BigDecimal preco = c.getPrecoMedio() != null ? c.getPrecoMedio() : BigDecimal.ZERO;
        return preco.multiply(BigDecimal.valueOf(qtd)).setScale(2, RoundingMode.HALF_UP);
    }

    private CartaPokemonDto toCartaDto(CartaPokemon c) {
        return new CartaPokemonDto(
                c.getId(),
                c.getColecao().getId(),
                c.getColecao().getNome(),
                c.getNumeroCarta(),
                c.getNome(),
                c.getRaridade(),
                c.getIdioma(),
                c.getEstado(),
                c.getVariante() != null ? c.getVariante() : "STANDARD",
                c.getQuantidade(),
                c.getPrecoMedio(),
                valorTotalCarta(c),
                c.getDataAtualizacaoPreco(),
                c.getImagemUrl(),
                c.getNotas()
        );
    }
}