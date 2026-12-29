package pt.lareiradoninho.service;

import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import pt.lareiradoninho.domain.*;
import pt.lareiradoninho.dto.TransacaoItemDto;
import pt.lareiradoninho.repository.*;
import pt.lareiradoninho.security.UtilizadorAutenticado;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ImportacaoCsvService {

    private static final DateTimeFormatter DATA_PT = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter DATA_HORA_REVOLUT = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss")
            .optionalStart()
            .appendFraction(ChronoField.NANO_OF_SECOND, 1, 9, true)
            .optionalEnd()
            .toFormatter();
    private static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private final ContaRepository contaRepository;
    private final CategoriaRepository categoriaRepository;
    private final TransacaoRepository transacaoRepository;
    private final UtilizadorRepository utilizadorRepository;
    private final BackupService backupService;

    private record RegraCategoria(List<String> categoriasAlvo, List<String> palavrasChave) {}

    public record ResultadoImportacao(
            int inseridos,
            int duplicados,
            int erros,
            BigDecimal saldoAtualConta,
            String backupFicheiro,
            List<TransacaoItemDto> transacoesInseridas
    ) {}

    @Transactional
    public ResultadoImportacao importar(MultipartFile ficheiro, Long contaId, UtilizadorAutenticado user) {
        Conta conta = contaRepository.findByIdAndAgregadoId(contaId, user.agregadoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conta não encontrada"));

        if (!Boolean.TRUE.equals(conta.getAtiva())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A conta selecionada está inativa e não permite importações."
            );
        }

        if ("MANUAL".equalsIgnoreCase(conta.getOrigem())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Esta conta é manual (" + conta.getNome() + "). Seleciona uma conta importada ou atualiza o saldo manualmente."
            );
        }

        Path backupPath = backupService.executarBackupAntesImportacao("import_csv_conta_" + contaId);
        String backupFicheiro = backupPath != null ? backupPath.getFileName().toString() : null;

        Utilizador pagador = utilizadorRepository.getReferenceById(user.id());

        Map<String, Categoria> categoriasPorNome = categoriaRepository
                .findByAgregadoIsNullOrAgregadoId(user.agregadoId())
                .stream()
                .collect(Collectors.toMap(c -> c.getNome().toLowerCase(), c -> c, (a, b) -> a));

        Categoria categoriaFallback = categoriasPorNome.containsKey("outro")
                ? categoriasPorNome.get("outro")
                : categoriasPorNome.get("outros");

        String conteudo = lerConteudoCsv(ficheiro);
        String cabecalho = extrairPrimeiraLinha(conteudo);
        boolean formatoRevolut = cabecalho.contains("\"Data de Conclusão\"") || cabecalho.contains("Data de Conclusão")
                || cabecalho.contains("\"Data de início\"") || cabecalho.contains("Data de início");

        if (formatoRevolut) {
            return importarRevolut(conteudo, conta, pagador, categoriasPorNome, categoriaFallback, backupFicheiro);
        }
        return importarCgd(conteudo, conta, pagador, categoriasPorNome, categoriaFallback, backupFicheiro);
    }

    private ResultadoImportacao importarRevolut(String conteudo,
                                                Conta conta,
                                                Utilizador pagador,
                                                Map<String, Categoria> categoriasPorNome,
                                                Categoria categoriaFallback,
                                                String backupFicheiro) {
        int inseridos = 0;
        int duplicados = 0;
        int erros = 0;
        BigDecimal ultimoSaldoRevolut = null;
        Map<String, Integer> ocorrenciasNoFicheiro = new HashMap<>();
        List<TransacaoItemDto> transacoesInseridas = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(',')
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();

        try (Reader reader = new StringReader(conteudo);
             CSVParser parser = new CSVParser(reader, format)) {

            for (CSVRecord row : parser) {
                try {
                    String estadoRaw = row.isMapped("Estado") ? row.get("Estado").trim().toUpperCase() : "CONCLUÍDA";
                    String estadoNormalizado = normalizarSemAcentos(estadoRaw).replaceAll("[^A-Z]", "");
                    if (!estadoNormalizado.isEmpty()
                            && !estadoNormalizado.equals("CONCLUIDA")
                            && !estadoNormalizado.equals("COMPLETED")) {
                        continue;
                    }

                    String tipoRevolut = row.isMapped("Tipo") ? row.get("Tipo").trim() : "";
                    String descricaoBase = row.isMapped("Descrição") ? row.get("Descrição").trim() : "";
                    String descricao = !descricaoBase.isBlank() ? descricaoBase : tipoRevolut;

                    String montanteRaw = row.get("Montante").trim();
                    BigDecimal valor = parseNumeroRevolut(montanteRaw);

                    BigDecimal comissao = BigDecimal.ZERO;
                    if (row.isMapped("Comissão")) {
                        String comissaoRaw = row.get("Comissão").trim();
                        if (!comissaoRaw.isBlank()) {
                            comissao = parseNumeroRevolut(comissaoRaw);
                        }
                    }

                    BigDecimal valorFinal = (valor.signum() < 0 && comissao.signum() > 0)
                            ? valor.subtract(comissao)
                            : valor;

                    String dataFimRaw = row.isMapped("Data de Conclusão") ? row.get("Data de Conclusão").trim() : "";
                    String dataInicioRaw = row.isMapped("Data de início") ? row.get("Data de início").trim() : "";
                    String dataEscolhida = !dataFimRaw.isBlank() ? dataFimRaw : dataInicioRaw;

                    OffsetDateTime dataTransacao = parseDataRevolut(dataEscolhida);

                    BigDecimal saldoApos = null;
                    if (row.isMapped("Saldo")) {
                        String saldoRaw = row.get("Saldo").trim();
                        if (!saldoRaw.isBlank()) {
                            saldoApos = parseNumeroRevolut(saldoRaw);
                            ultimoSaldoRevolut = saldoApos;
                        }
                    }

                    String chaveBase = conta.getId() + "|REVOLUT|" + dataTransacao + "|"
                            + valorFinal.stripTrailingZeros().toPlainString() + "|"
                            + normalizarSemAcentos(tipoRevolut).toLowerCase() + "|"
                            + normalizarSemAcentos(descricao).toLowerCase() + "|"
                            + (saldoApos != null ? saldoApos.stripTrailingZeros().toPlainString() : "");

                    int seq = ocorrenciasNoFicheiro.merge(chaveBase, 1, Integer::sum);
                    String hash = gerarHash(chaveBase + "#" + seq);

                    if (jaFoiImportadoOuDividido(hash)) {
                        duplicados++;
                        continue;
                    }

                    Categoria categoria = categorizarAutomaticamente(descricao, categoriasPorNome, categoriaFallback);
                    String tipoMovimento = determinarTipoMovimento(tipoRevolut, descricao, categoria, valorFinal);

                    Transacao transacao = Transacao.builder()
                            .agregado(conta.getAgregado())
                            .conta(conta)
                            .categoria(categoria)
                            .pagador(pagador)
                            .tipoMovimento(tipoMovimento)
                            .valor(valorFinal)
                            .descricao(descricao)
                            .dataTransacao(dataTransacao)
                            .ePartilhado(Boolean.TRUE.equals(conta.getEConjunta()))
                            .hashImportacao(hash)
                            .build();

                    Transacao guardada = transacaoRepository.save(transacao);
                    transacoesInseridas.add(toDto(guardada));
                    inseridos++;
                } catch (Exception e) {
                    erros++;
                }
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erro ao ler ficheiro CSV do Revolut: " + e.getMessage());
        }

        if (ultimoSaldoRevolut != null) {
            conta.setSaldoAtual(ultimoSaldoRevolut);
            conta.setDataSaldoManual(OffsetDateTime.now(LISBOA));
            contaRepository.save(conta);
        }

        return new ResultadoImportacao(inseridos, duplicados, erros, conta.getSaldoAtual(), backupFicheiro, transacoesInseridas);
    }

    private ResultadoImportacao importarCgd(String conteudo,
                                            Conta conta,
                                            Utilizador pagador,
                                            Map<String, Categoria> categoriasPorNome,
                                            Categoria categoriaFallback,
                                            String backupFicheiro) {
        int inseridos = 0;
        int duplicados = 0;
        int erros = 0;
        BigDecimal ultimoSaldoAposMovimento = null;
        Map<String, Integer> ocorrenciasNoFicheiro = new HashMap<>();
        List<TransacaoItemDto> transacoesInseridas = new ArrayList<>();

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(';')
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();

        try (Reader reader = new StringReader(conteudo);
             CSVParser parser = new CSVParser(reader, format)) {

            for (CSVRecord row : parser) {
                try {
                    String descricao = row.isMapped("Descrição") ? row.get("Descrição") : "";
                    String montanteRaw = parseNumeroPt(row.get("Montante"));
                    BigDecimal valor = new BigDecimal(montanteRaw);

                    String dataValorRaw = row.isMapped("Data-valor") ? row.get("Data-valor") : "";
                    String dataMovRaw = row.isMapped("Data mov.") ? row.get("Data mov.") : "";

                    String dataEscolhidaRaw = !dataValorRaw.isBlank() ? dataValorRaw : dataMovRaw;

                    LocalDate dataLocal = dataEscolhidaRaw.isBlank()
                            ? LocalDate.now(LISBOA)
                            : LocalDate.parse(dataEscolhidaRaw.trim(), DATA_PT);

                    OffsetDateTime dataTransacao = dataLocal.atStartOfDay(LISBOA).toOffsetDateTime();
                    BigDecimal saldoAposMov = null;
                    if (row.isMapped("Saldo contabilístico após movimento")) {
                        String saldoRaw = row.get("Saldo contabilístico após movimento");
                        if (saldoRaw != null && !saldoRaw.isBlank()) {
                            saldoAposMov = new BigDecimal(parseNumeroPt(saldoRaw));
                            if (ultimoSaldoAposMovimento == null) {
                                ultimoSaldoAposMovimento = saldoAposMov;
                            }
                        }
                    }

                    String chaveBase = conta.getId() + "|" + dataLocal + "|"
                            + valor.stripTrailingZeros().toPlainString() + "|"
                            + normalizarSemAcentos(descricao.trim()).toLowerCase() + "|"
                            + (saldoAposMov != null ? saldoAposMov.stripTrailingZeros().toPlainString() : "");

                    int seq = ocorrenciasNoFicheiro.merge(chaveBase, 1, Integer::sum);
                    String hash = gerarHash(chaveBase + "#" + seq);

                    if (jaFoiImportadoOuDividido(hash)) {
                        duplicados++;
                        continue;
                    }

                    Categoria categoria = categorizarAutomaticamente(descricao, categoriasPorNome, categoriaFallback);
                    String tipoMovimento = determinarTipoMovimento("", descricao, categoria, valor);

                    Transacao transacao = Transacao.builder()
                            .agregado(conta.getAgregado())
                            .conta(conta)
                            .categoria(categoria)
                            .pagador(pagador)
                            .tipoMovimento(tipoMovimento)
                            .valor(valor)
                            .descricao(descricao)
                            .dataTransacao(dataTransacao)
                            .ePartilhado(Boolean.TRUE.equals(conta.getEConjunta()))
                            .hashImportacao(hash)
                            .build();

                    Transacao guardada = transacaoRepository.save(transacao);
                    transacoesInseridas.add(toDto(guardada));
                    inseridos++;
                } catch (Exception e) {
                    erros++;
                }
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erro ao ler ficheiro CSV: " + e.getMessage());
        }

        if (ultimoSaldoAposMovimento != null) {
            conta.setSaldoAtual(ultimoSaldoAposMovimento);
            contaRepository.save(conta);
        }

        return new ResultadoImportacao(inseridos, duplicados, erros, conta.getSaldoAtual(), backupFicheiro, transacoesInseridas);
    }

    private TransacaoItemDto toDto(Transacao t) {
        return new TransacaoItemDto(
                t.getId(),
                t.getDataTransacao().atZoneSameInstant(LISBOA).toLocalDate(),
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
        );
    }

    private String determinarTipoMovimento(String tipoRevolut, String descricao, Categoria categoria, BigDecimal valor) {
        String descLower = normalizarSemAcentos(descricao != null ? descricao : "").toLowerCase();
        String tipoLower = normalizarSemAcentos(tipoRevolut != null ? tipoRevolut : "").toLowerCase();
        String catNome = normalizarSemAcentos(categoria != null && categoria.getNome() != null ? categoria.getNome() : "").toLowerCase();

        boolean ehTransferencia = catNome.contains("transfer")
                || descLower.contains("trf laura abrantes")
                || descLower.contains("tfi laura abrantes")
                || descLower.contains("carregamento de laura abrantes")
                || tipoLower.contains("carregamento")
                || tipoLower.contains("top-up")
                || tipoLower.contains("transfer")
                || descLower.startsWith("carregamento ");

        if (ehTransferencia) {
            return "TRANSFERENCIA";
        }
        return valor.signum() >= 0 ? "RECEITA" : "DESPESA";
    }

    private OffsetDateTime parseDataRevolut(String raw) {
        if (raw == null || raw.isBlank()) {
            return OffsetDateTime.now(LISBOA);
        }
        LocalDateTime ldt = LocalDateTime.parse(raw.trim(), DATA_HORA_REVOLUT);
        return ldt.atZone(LISBOA).toOffsetDateTime();
    }

    private String lerConteudoCsv(MultipartFile ficheiro) {
        try {
            byte[] bytes = ficheiro.getBytes();
            String textoUtf8 = new String(bytes, StandardCharsets.UTF_8);
            if (textoUtf8.indexOf('\uFFFD') >= 0) {
                return new String(bytes, WINDOWS_1252);
            }
            return textoUtf8;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erro ao ler ficheiro CSV: " + e.getMessage());
        }
    }

    private String extrairPrimeiraLinha(String conteudo) {
        if (conteudo == null || conteudo.isEmpty()) {
            return "";
        }
        int idx = conteudo.indexOf('\n');
        String linha = idx >= 0 ? conteudo.substring(0, idx) : conteudo;
        return linha.replace("\r", "");
    }

    private Categoria categorizarAutomaticamente(String descricao,
                                                 Map<String, Categoria> categorias,
                                                 Categoria fallback) {
        if (descricao == null || descricao.isBlank()) {
            return fallback;
        }

        String texto = normalizarSemAcentos(descricao).toLowerCase();

        for (RegraCategoria regra : REGRAS_CATEGORIA) {
            boolean bateu = regra.palavrasChave().stream()
                    .map(p -> normalizarSemAcentos(p).toLowerCase())
                    .anyMatch(texto::contains);
            if (bateu) {
                for (String nomeCat : regra.categoriasAlvo()) {
                    Categoria encontrada = categorias.get(nomeCat.toLowerCase());
                    if (encontrada != null) {
                        return encontrada;
                    }
                }
            }
        }

        return fallback;
    }

    private BigDecimal parseNumeroRevolut(String raw) {
        String limpo = raw.trim().replace(" ", "");
        if (limpo.contains(",") && !limpo.contains(".")) {
            limpo = limpo.replace(",", ".");
        } else if (limpo.contains(",") && limpo.contains(".")) {
            limpo = limpo.replace(".", "").replace(",", ".");
        }
        return new BigDecimal(limpo);
    }

    private String parseNumeroPt(String raw) {
        return raw.trim().replace(".", "").replace(",", ".");
    }

    private String normalizarSemAcentos(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }

    private String gerarHash(String base) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(base.getBytes(StandardCharsets.UTF_8)));
    }

    private boolean jaFoiImportadoOuDividido(String hash) {
        return transacaoRepository.existsByHashImportacao(hash)
                || transacaoRepository.existsByHashImportacaoStartingWith(hash + "#split");
    }

    private static final List<RegraCategoria> REGRAS_CATEGORIA = List.of(
            new RegraCategoria(
                    List.of("salário"),
                    List.of("trf una seguros de vi", "trf devoteampt s a", "trf boldint s a", "trf multipessoal empr")
            ),
            new RegraCategoria(
                    List.of("porquinho"),
                    List.of(
                            "ornimundo", "qta ana e os bichos", "centro veterinario",
                            "agriloja ate breve", "eupago- inst pag ldap", "viveiros dulce lda s",
                            "utad", "kiwoko", "exonimalia"
                    )
            ),
            new RegraCategoria(
                    List.of("supermercado"),
                    List.of(
                            "lidl agradece", "mercadona", "compras c.deb e lecle",
                            "continente braga", "inter vila do prado",
                            "trf p2p mercadona lam", "interalmirante super", "mini mercado vicente",
                            "continente cal rainh", "e leclerc caldas da", "continente",
                            "continente braga b", "intermarche braga", "pedro fernando gomesp",
                            "aldi braga", "mercadona b", "continente bom dia b",
                            "intermarche s martin", "pingo doce s"
                    )
            ),
            new RegraCategoria(
                    List.of("restaurante"),
                    List.of(
                            "mcdonalds dume", "h3 nova arcada", "arcadia", "amorino braga b",
                            "bk27601- braga norte", "uber eats", "mcdonalds mt5", "mcdonalds", "pizza hut b. arcada",
                            "domirest - quinta da", "rustikbalcony lda", "pastelariavilaverden",
                            "rest shoyu", "kfc campo 24 agosto", "mc donalds", "pastelaria baba",
                            "brasa rio", "cervejaria begueiro", "rest himasusushi",
                            "camada francesinhas", "compras c.deb glovo 1", "mcdonalds mtb",
                            "rest ramen shifu", "taco bell braga arca", "sabores do lima",
                            "o brunch cafe", "oliveira rendeiro", "churrascaria casal",
                            "mcdonalds dume d", "pizza hut p", "bk27601- braga norteb",
                            "tomatino nova arcada", "taberna belga 1", "eataly shop braga",
                            "compras c.deb domino", "chic et sucre", "tuna burguer",
                            "marisco100culpa", "compras c.deb uber e", "bk24277 vila real dr",
                            "compras c.deb starbuc", "la mafia la mesa", "sogenave vendig c",
                            "compras c.deb cafe vi", "arcadia nova arcada b", "casa das natas 3 b"
                    )
            ),
            new RegraCategoria(
                    List.of("transporte"),
                    List.of(
                            "via verde", "compras c.deb elecler", "via verde 1",
                            "via verde 2", "logo", "bx valor 03-transacco 1",
                            "bx valor 03-transacco 2", "e leclerc braga", "cp c"
                    )
            ),
            new RegraCategoria(
                    List.of("habitação"),
                    List.of(
                            "compras c.deb ikea br", "leroy merlin braga", "tfi juvenalia isabel",
                            "leroy merlin braga b", "bcm bricolage sa b", "compras c.deb worten",
                            "darty braga", "servicos municipaliza", "rubis energia portuga",
                            "mega china", "cores d elegancia", "radio popular", "feira dos sofas",
                            "arm fancy allegory", "trf rubis energia por"
                    )
            ),
            new RegraCategoria(
                    List.of("saúde"),
                    List.of(
                            "farmacia loureiro", "fidelidade companhi", "farmacia loureiro 4",
                            "wells saude braga b", "wells saude braga", "farmacia braga s"
                    )
            ),
            new RegraCategoria(
                    List.of("telecomunicação"),
                    List.of("meo sa", "vodafone")
            ),
            new RegraCategoria(
                    List.of("transferência"),
                    List.of(
                            "tfi joao paulo simoes", "tfi beatriz abrantes", "trf mbway 931xxx214",
                            "trf mbway 925xxx925", "trf cxdol", "trf boldint sa",
                            "trf mbway 918xxx840", "trf mbway 961xxx266", "trf mbway 915xxx181",
                            "trf mbway 939xxx469", "tfi prestigio global", "trf masquept portuga",
                            "tfi laura abrantes ol", "tfi maria fernanda li 1",
                            "tfi maria fernanda li 2", "trf reembolsos irs",
                            "trf laura abrantes", "carregamento de laura abrantes"
                    )
            ),
            new RegraCategoria(
                    List.of("extra"),
                    List.of("tfi trustly group ab", "tfi ines raquel alves")
            ),
            new RegraCategoria(
                    List.of("compras online"),
                    List.of("compras c.deb www.ama", "compras c.deb amazon")
            ),
            new RegraCategoria(
                    List.of("investimento"),
                    List.of("altice pay, s.a", "ctt correios portugal")
            ),
            new RegraCategoria(
                    List.of("lazer"),
                    List.of("comissao compras fora", "steamgames.com")
            ),
            new RegraCategoria(
                    List.of("dívida"),
                    List.of("tfi maria fernanda li")
            ),
            new RegraCategoria(
                    List.of("coleção pokémon"),
                    List.of("drawstep b")
            )
    );
}