package pt.lareiradoninho.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.lareiradoninho.domain.Agregado;
import pt.lareiradoninho.domain.CartaPokemon;
import pt.lareiradoninho.domain.ColecaoPokemon;
import pt.lareiradoninho.domain.Conta;
import pt.lareiradoninho.domain.Utilizador;
import pt.lareiradoninho.repository.AgregadoRepository;
import pt.lareiradoninho.repository.CartaPokemonRepository;
import pt.lareiradoninho.repository.ColecaoPokemonRepository;
import pt.lareiradoninho.repository.ContaRepository;
import pt.lareiradoninho.repository.UtilizadorRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final Set<Integer> DELTA_EXCLUIDOS_PARALLEL = Set.of(
            11, 14, 23, 29, 33, 47, 67, 69, 84, 88
    );

    private static final Set<Integer> PITCH_BLACK_EXCLUIDOS_PARALLEL = Set.of(
            8, 16, 27, 31, 38, 45, 55, 65
    );

    private final AgregadoRepository agregadoRepository;
    private final UtilizadorRepository utilizadorRepository;
    private final ContaRepository contaRepository;
    private final ColecaoPokemonRepository colecaoPokemonRepository;
    private final CartaPokemonRepository cartaPokemonRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    @Value("${app.seed.joao-password:troca-esta-pass}")
    private String joaoPassword;

    @Value("${app.seed.laura-password:troca-esta-pass}")
    private String lauraPassword;

    private record CartaSeed(String numeroCarta, String nome, String raridade) {}
    private record CartaCompletaSeed(
            String numeroCarta,
            String nome,
            String raridade,
            String idioma,
            String estado,
            String variante,
            int quantidade,
            BigDecimal precoMedio,
            String imagemUrl,
            String notas
    ) {}
    private record QtdInicial(int numInt, String variante, int quantidade) {}

    @Override
    @Transactional
    public void run(String... args) {
        Agregado agregado;
        if (agregadoRepository.count() == 0) {
            log.info("A criar agregado, utilizadores e contas iniciais...");

            agregado = agregadoRepository.save(Agregado.builder()
                    .nome("Lareira do Ninho")
                    .regraDivisao("METADE")
                    .build());

            Utilizador joao = utilizadorRepository.save(Utilizador.builder()
                    .agregado(agregado)
                    .nome("João")
                    .email("joao@lareiradoninho.local")
                    .passwordHash(passwordEncoder.encode(joaoPassword))
                    .salarioBase(new BigDecimal("1569.09"))
                    .subsidioAlimentacao(new BigDecimal("219.66"))
                    .seguroCapitalizacao(new BigDecimal("601.23"))
                    .build());

            Utilizador laura = utilizadorRepository.save(Utilizador.builder()
                    .agregado(agregado)
                    .nome("Laura")
                    .email("laura@lareiradoninho.local")
                    .passwordHash(passwordEncoder.encode(lauraPassword))
                    .build());

            // Conta Conjunta CGD
            contaRepository.save(Conta.builder()
                    .agregado(agregado)
                    .nome("Conta Conjunta CGD")
                    .banco("CGD")
                    .tipo("CORRENTE")
                    .origem("IMPORTADA")
                    .eConjunta(true)
                    .visibilidade("PARTILHADO")
                    .build());

            // Contas pessoais e Certificados de Aforro
            contaRepository.save(Conta.builder()
                    .agregado(agregado).dono(joao)
                    .nome("Moey João").banco("MOEY").tipo("CORRENTE").origem("IMPORTADA")
                    .build());

            contaRepository.save(Conta.builder()
                    .agregado(agregado).dono(laura)
                    .nome("Revolut Laura").banco("REVOLUT").tipo("CORRENTE").origem("IMPORTADA")
                    .build());

            contaRepository.save(Conta.builder()
                    .agregado(agregado)
                    .nome("Certificados de Aforro").banco("AFORRO").tipo("POUPANCA")
                    .origem("MANUAL").saldoAtual(new BigDecimal("6025.44")).eConjunta(true)
                    .build());

            log.info("Seed inicial concluído com sucesso.");
        } else {
            agregado = agregadoRepository.findAll().stream()
                    .findFirst()
                    .orElse(null);
        }

        if (agregado != null && colecaoPokemonRepository.findByAgregadoIdOrderByAnoDescNomeAsc(agregado.getId()).isEmpty()) {
            seedColecoesPokemon(agregado);
        }

        if (agregado != null) {
            seedLogosColecoesPokemon(agregado);
            seedImagens30thCelebration(agregado);
            seedItensColecaoPokemon(agregado);
            seedMcDonaldsColecao(agregado);
        }
    }

    private void seedImagens30thCelebration(Agregado agregado) {
        String sql = "UPDATE cartas_pokemon cp " +
                "SET imagem_url = CASE " +
                "  WHEN cp.variante = 'PARALLEL' THEN 'assets/pokemon/30th-celebration/' || LOWER(REGEXP_REPLACE(REGEXP_REPLACE(cp.numero_carta, '[/ ]', '-', 'g'), '[^a-z0-9_-]', '', 'g')) || '-parallel.webp' " +
                "  ELSE 'assets/pokemon/30th-celebration/' || LOWER(REGEXP_REPLACE(REGEXP_REPLACE(cp.numero_carta, '[/ ]', '-', 'g'), '[^a-z0-9_-]', '', 'g')) || '.webp' " +
                "END " +
                "FROM colecoes_pokemon col " +
                "WHERE cp.colecao_id = col.id " +
                "  AND col.agregado_id = ? " +
                "  AND col.codigo = '30TH EN' " +
                "  AND (cp.imagem_url IS NULL OR cp.imagem_url = '' OR cp.imagem_url LIKE '/assets/%')";
        try {
            int atualizadas = jdbcTemplate.update(sql, agregado.getId());
            if (atualizadas > 0) {
                log.info("Atualizadas {} imagem_url relativas de 30th Celebration.", atualizadas);
            }
        } catch (Exception ex) {
            log.warn("Não foi possível atualizar imagem_url de 30th Celebration: {}", ex.getMessage());
        }
    }

    private void seedLogosColecoesPokemon(Agregado agregado) {
        String sql = "UPDATE colecoes_pokemon SET imagem_url = ? " +
                "WHERE agregado_id = ? AND (codigo = ? OR nome = ?) " +
                "AND (imagem_url IS NULL OR imagem_url = '')";
        try {
            jdbcTemplate.update(sql, "https://assets.tcgdex.net/en/me/me03/logo.webp", agregado.getId(), "POR EN", "Perfect Order");
            jdbcTemplate.update(sql, "https://assets.tcgdex.net/en/me/me05/logo.webp", agregado.getId(), "PBL EN", "Pitch Black");
        } catch (Exception ex) {
            log.warn("Não foi possível atualizar logos das coleções Pokémon: {}", ex.getMessage());
        }
    }

    private void seedMcDonaldsColecao(Agregado agregado) {
        ColecaoPokemon mcd = criarOuObterColecao(agregado, "McDonald's", "MCD EN", 2026, 15);

        List<QtdInicial> cartasMcd = List.of(
                new QtdInicial(1, "STANDARD", 1),
                new QtdInicial(4, "STANDARD", 1),
                new QtdInicial(5, "STANDARD", 1),
                new QtdInicial(6, "STANDARD", 1),
                new QtdInicial(7, "STANDARD", 2),
                new QtdInicial(8, "STANDARD", 1),
                new QtdInicial(10, "STANDARD", 1),
                new QtdInicial(12, "STANDARD", 2),
                new QtdInicial(14, "STANDARD", 2)
        );

        String sqlCheck = "SELECT COUNT(*) FROM cartas_pokemon WHERE colecao_id = ? AND numero_carta = ? AND variante = ?";
        String sqlInsert = "INSERT INTO cartas_pokemon (colecao_id, agregado_id, numero_carta, nome, raridade, idioma, estado, variante, quantidade, preco_medio) " +
                "VALUES (?, ?, ?, ?, NULL, 'EN', 'NM', ?, ?, 0.00)";

        try {
            int inseridas = 0;
            for (QtdInicial q : cartasMcd) {
                String numFormatado = String.format("%03d", q.numInt());
                Integer count = jdbcTemplate.queryForObject(sqlCheck, Integer.class, mcd.getId(), numFormatado, q.variante());
                if (count == null || count == 0) {
                    jdbcTemplate.update(
                            sqlInsert,
                            mcd.getId(),
                            agregado.getId(),
                            numFormatado,
                            "McDonald's #" + numFormatado,
                            q.variante(),
                            q.quantidade()
                    );
                    inseridas++;
                }
            }
            if (inseridas > 0) {
                log.info("Seed da coleção McDonald's concluído ({} carta(s) adicionada(s)).", inseridas);
            }
        } catch (Exception ex) {
            log.warn("Não foi possível semear cartas da coleção McDonald's: {}", ex.getMessage());
        }
    }

    private void seedItensColecaoPokemon(Agregado agregado) {
        List<String> miniTins = List.of(
                "30th Celebration Mini Tin - Moltres and Articuno",
                "30th Celebration Mini Tin - Espeon and Meowth",
                "30th Celebration Mini Tin - Greninja and Volbeat",
                "30th Celebration Mini Tin - Pikachu and Toxel"
        );

        String sqlCheck = "SELECT COUNT(*) FROM itens_colecao_pokemon WHERE agregado_id = ? AND tipo = 'MINI_TIN' AND nome = ?";
        String sqlInsert = "INSERT INTO itens_colecao_pokemon (agregado_id, tipo, nome, colecao_ref, idioma, estado, quantidade, preco_medio, notas) " +
                "VALUES (?, 'MINI_TIN', ?, '30TH EN', 'EN', 'OPENED', 1, 0.00, ?)";

        try {
            int inseridos = 0;
            for (String nome : miniTins) {
                Integer count = jdbcTemplate.queryForObject(sqlCheck, Integer.class, agregado.getId(), nome);
                if (count == null || count == 0) {
                    jdbcTemplate.update(sqlInsert, agregado.getId(), nome, "Aberta com os dois stickers");
                    inseridos++;
                }
            }
            if (inseridos > 0) {
                log.info("Seed de {} Mini Tin(s) 30th Celebration concluído.", inseridos);
            }
        } catch (Exception ex) {
            log.warn("Não foi possível semear itens_colecao_pokemon (verifica se a migração V2 já foi aplicada): {}", ex.getMessage());
        }
    }

    private void seedColecoesPokemon(Agregado agregado) {
        log.info("A criar coleções e cartas Pokémon iniciais (PBL EN, DLR EN, 30TH EN, OBF EN, POR EN)...");

        ColecaoPokemon pitchBlack = criarOuObterColecao(agregado, "Pitch Black", "PBL EN", 2026, 194);
        ColecaoPokemon deltaReign = criarOuObterColecao(agregado, "Delta Reign", "DLR EN", 2026, 228);
        ColecaoPokemon celebration30th = criarOuObterColecao(agregado, "30th Celebration", "30TH EN", 2026, 199);
        ColecaoPokemon obsidianFlames = criarOuObterColecao(agregado, "Obsidian Flames", "OBF EN", 2023, 406);
        ColecaoPokemon perfectOrder = criarOuObterColecao(agregado, "Perfect Order", "POR EN", 2026, 203);

        Map<String, List<QtdInicial>> quantidadesPorColecao = Map.of(
                "Pitch Black", List.of(
                        new QtdInicial(2, "STANDARD", 2),
                        new QtdInicial(3, "STANDARD", 1),
                        new QtdInicial(3, "PARALLEL", 1),
                        new QtdInicial(5, "STANDARD", 1),
                        new QtdInicial(5, "PARALLEL", 1),
                        new QtdInicial(6, "STANDARD", 2),
                        new QtdInicial(7, "STANDARD", 1),
                        new QtdInicial(7, "PARALLEL", 1),
                        new QtdInicial(9, "STANDARD", 2),
                        new QtdInicial(9, "PARALLEL", 1),
                        new QtdInicial(10, "STANDARD", 1),
                        new QtdInicial(11, "STANDARD", 1),
                        new QtdInicial(12, "STANDARD", 1),
                        new QtdInicial(12, "PARALLEL", 1),
                        new QtdInicial(14, "STANDARD", 1),
                        new QtdInicial(15, "STANDARD", 1),
                        new QtdInicial(17, "STANDARD", 2),
                        new QtdInicial(18, "STANDARD", 2),
                        new QtdInicial(19, "PARALLEL", 1),
                        new QtdInicial(21, "STANDARD", 2),
                        new QtdInicial(21, "PARALLEL", 1),
                        new QtdInicial(22, "PARALLEL", 1),
                        new QtdInicial(23, "STANDARD", 1),
                        new QtdInicial(23, "PARALLEL", 1),
                        new QtdInicial(25, "STANDARD", 1),
                        new QtdInicial(27, "STANDARD", 1),
                        new QtdInicial(28, "STANDARD", 1),
                        new QtdInicial(29, "PARALLEL", 1),
                        new QtdInicial(30, "STANDARD", 2),
                        new QtdInicial(31, "STANDARD", 1),
                        new QtdInicial(34, "STANDARD", 1),
                        new QtdInicial(39, "STANDARD", 2),
                        new QtdInicial(40, "STANDARD", 2),
                        new QtdInicial(42, "STANDARD", 3),
                        new QtdInicial(43, "STANDARD", 2),
                        new QtdInicial(45, "STANDARD", 1),
                        new QtdInicial(46, "STANDARD", 1),
                        new QtdInicial(47, "STANDARD", 1),
                        new QtdInicial(50, "STANDARD", 1),
                        new QtdInicial(51, "STANDARD", 1),
                        new QtdInicial(52, "STANDARD", 2),
                        new QtdInicial(54, "STANDARD", 2),
                        new QtdInicial(57, "PARALLEL", 1),
                        new QtdInicial(58, "STANDARD", 2),
                        new QtdInicial(58, "PARALLEL", 1),
                        new QtdInicial(60, "STANDARD", 2),
                        new QtdInicial(60, "PARALLEL", 1),
                        new QtdInicial(61, "STANDARD", 1),
                        new QtdInicial(62, "PARALLEL", 1),
                        new QtdInicial(63, "STANDARD", 2),
                        new QtdInicial(64, "STANDARD", 2),
                        new QtdInicial(66, "STANDARD", 1),
                        new QtdInicial(66, "PARALLEL", 1),
                        new QtdInicial(67, "STANDARD", 2),
                        new QtdInicial(67, "PARALLEL", 1),
                        new QtdInicial(68, "STANDARD", 2),
                        new QtdInicial(69, "STANDARD", 2),
                        new QtdInicial(70, "STANDARD", 2),
                        new QtdInicial(72, "STANDARD", 1),
                        new QtdInicial(73, "STANDARD", 2),
                        new QtdInicial(74, "STANDARD", 1),
                        new QtdInicial(74, "PARALLEL", 1),
                        new QtdInicial(75, "STANDARD", 2),
                        new QtdInicial(77, "STANDARD", 1),
                        new QtdInicial(78, "STANDARD", 2),
                        new QtdInicial(78, "PARALLEL", 1),
                        new QtdInicial(80, "STANDARD", 1),
                        new QtdInicial(81, "STANDARD", 2),
                        new QtdInicial(81, "PARALLEL", 1),
                        new QtdInicial(84, "STANDARD", 1)
                ),
                "Delta Reign", List.of(
                        new QtdInicial(1, "STANDARD", 1),
                        new QtdInicial(3, "STANDARD", 1),
                        new QtdInicial(4, "STANDARD", 1),
                        new QtdInicial(4, "PARALLEL", 1),
                        new QtdInicial(5, "PARALLEL", 1),
                        new QtdInicial(6, "STANDARD", 1),
                        new QtdInicial(7, "STANDARD", 1),
                        new QtdInicial(7, "PARALLEL", 1),
                        new QtdInicial(9, "STANDARD", 1),
                        new QtdInicial(9, "PARALLEL", 1),
                        new QtdInicial(10, "STANDARD", 1),
                        new QtdInicial(13, "STANDARD", 1),
                        new QtdInicial(14, "STANDARD", 1),
                        new QtdInicial(15, "STANDARD", 1),
                        new QtdInicial(16, "PARALLEL", 1),
                        new QtdInicial(17, "STANDARD", 1),
                        new QtdInicial(18, "PARALLEL", 1),
                        new QtdInicial(19, "STANDARD", 1),
                        new QtdInicial(20, "STANDARD", 1),
                        new QtdInicial(21, "STANDARD", 1),
                        new QtdInicial(21, "PARALLEL", 1),
                        new QtdInicial(22, "STANDARD", 1),
                        new QtdInicial(24, "STANDARD", 1),
                        new QtdInicial(25, "STANDARD", 1),
                        new QtdInicial(26, "PARALLEL", 1),
                        new QtdInicial(28, "STANDARD", 2),
                        new QtdInicial(31, "STANDARD", 1),
                        new QtdInicial(32, "STANDARD", 1),
                        new QtdInicial(33, "STANDARD", 1),
                        new QtdInicial(34, "STANDARD", 1),
                        new QtdInicial(35, "STANDARD", 1),
                        new QtdInicial(36, "STANDARD", 2),
                        new QtdInicial(36, "PARALLEL", 1),
                        new QtdInicial(37, "STANDARD", 1),
                        new QtdInicial(38, "STANDARD", 1),
                        new QtdInicial(39, "STANDARD", 1),
                        new QtdInicial(40, "STANDARD", 2),
                        new QtdInicial(42, "STANDARD", 2),
                        new QtdInicial(43, "STANDARD", 3),
                        new QtdInicial(43, "PARALLEL", 1),
                        new QtdInicial(45, "STANDARD", 1),
                        new QtdInicial(45, "PARALLEL", 1),
                        new QtdInicial(46, "STANDARD", 3),
                        new QtdInicial(46, "PARALLEL", 1),
                        new QtdInicial(48, "STANDARD", 2),
                        new QtdInicial(49, "STANDARD", 2),
                        new QtdInicial(49, "PARALLEL", 1),
                        new QtdInicial(50, "STANDARD", 1),
                        new QtdInicial(51, "STANDARD", 1),
                        new QtdInicial(51, "PARALLEL", 1),
                        new QtdInicial(52, "STANDARD", 1),
                        new QtdInicial(53, "STANDARD", 2),
                        new QtdInicial(54, "STANDARD", 2),
                        new QtdInicial(55, "STANDARD", 2),
                        new QtdInicial(55, "PARALLEL", 1),
                        new QtdInicial(56, "STANDARD", 2),
                        new QtdInicial(57, "STANDARD", 1),
                        new QtdInicial(58, "STANDARD", 2),
                        new QtdInicial(61, "PARALLEL", 1),
                        new QtdInicial(62, "STANDARD", 1),
                        new QtdInicial(63, "STANDARD", 1),
                        new QtdInicial(65, "STANDARD", 1),
                        new QtdInicial(65, "PARALLEL", 1),
                        new QtdInicial(66, "STANDARD", 2),
                        new QtdInicial(68, "PARALLEL", 1),
                        new QtdInicial(69, "STANDARD", 1),
                        new QtdInicial(70, "STANDARD", 1),
                        new QtdInicial(71, "STANDARD", 2),
                        new QtdInicial(73, "STANDARD", 1),
                        new QtdInicial(74, "STANDARD", 1),
                        new QtdInicial(75, "PARALLEL", 1),
                        new QtdInicial(76, "STANDARD", 1),
                        new QtdInicial(77, "STANDARD", 2),
                        new QtdInicial(78, "STANDARD", 1),
                        new QtdInicial(80, "STANDARD", 2),
                        new QtdInicial(81, "STANDARD", 1),
                        new QtdInicial(82, "STANDARD", 1),
                        new QtdInicial(85, "STANDARD", 2),
                        new QtdInicial(86, "STANDARD", 1),
                        new QtdInicial(86, "PARALLEL", 1),
                        new QtdInicial(87, "STANDARD", 1),
                        new QtdInicial(88, "STANDARD", 1),
                        new QtdInicial(89, "STANDARD", 1),
                        new QtdInicial(90, "PARALLEL", 1),
                        new QtdInicial(91, "STANDARD", 1),
                        new QtdInicial(93, "STANDARD", 2),
                        new QtdInicial(94, "STANDARD", 1),
                        new QtdInicial(95, "STANDARD", 1),
                        new QtdInicial(100, "STANDARD", 1),
                        new QtdInicial(100, "PARALLEL", 1),
                        new QtdInicial(101, "STANDARD", 1),
                        new QtdInicial(102, "STANDARD", 1),
                        new QtdInicial(103, "STANDARD", 1),
                        new QtdInicial(112, "STANDARD", 1)
                ),
                "Obsidian Flames", List.of(
                        new QtdInicial(26, "STANDARD", 1),
                        new QtdInicial(27, "STANDARD", 1),
                        new QtdInicial(28, "PARALLEL", 1)
                ),
                "Perfect Order", List.of(
                        new QtdInicial(11, "STANDARD", 1),
                        new QtdInicial(67, "STANDARD", 1),
                        new QtdInicial(74, "PARALLEL", 1)
                )
        );

        inserirCartasColecao(agregado, pitchBlack, List.of(
                new CartaSeed("001", "Tropius", "Common"),
                new CartaSeed("002", "Grubbin", "Common"),
                new CartaSeed("003", "Fomantis", "Common"),
                new CartaSeed("004", "Lurantis ex", "Double Rare"),
                new CartaSeed("005", "Poltchageist", "Common"),
                new CartaSeed("006", "Sinistcha", "Uncommon"),
                new CartaSeed("007", "Heatran", "Uncommon"),
                new CartaSeed("008", "Mega Delphox ex", "Double Rare"),
                new CartaSeed("009", "Sizzlipede", "Common"),
                new CartaSeed("010", "Centiskorch", "Common"),
                new CartaSeed("011", "Charcadet", "Common"),
                new CartaSeed("012", "Armarouge", "Rare"),
                new CartaSeed("013", "Goldeen", "Common"),
                new CartaSeed("014", "Seaking", "Uncommon"),
                new CartaSeed("015", "Wailmer", "Common"),
                new CartaSeed("016", "Wailord ex", "Double Rare"),
                new CartaSeed("017", "Relicanth", "Uncommon"),
                new CartaSeed("018", "Popplio", "Common"),
                new CartaSeed("019", "Brionne", "Uncommon"),
                new CartaSeed("020", "Primarina", "Rare"),
                new CartaSeed("021", "Finizen", "Common"),
                new CartaSeed("022", "Palafin", "Uncommon"),
                new CartaSeed("023", "Electrike", "Common"),
                new CartaSeed("024", "Manectric", "Uncommon"),
                new CartaSeed("025", "Charjabug", "Uncommon"),
                new CartaSeed("026", "Vikavolt", "Common"),
                new CartaSeed("027", "Mega Zeraora ex", "Double Rare"),
                new CartaSeed("028", "Miraidon", "Rare"),
                new CartaSeed("029", "Slowpoke", "Common"),
                new CartaSeed("030", "Slowbro", "Uncommon"),
                new CartaSeed("031", "Mega Slowbro ex", "Double Rare"),
                new CartaSeed("032", "Jynx", "Common"),
                new CartaSeed("033", "Shuppet", "Common"),
                new CartaSeed("034", "Banette", "Uncommon"),
                new CartaSeed("035", "Spiritomb", "Rare"),
                new CartaSeed("036", "Litwick", "Common"),
                new CartaSeed("037", "Lampent", "Uncommon"),
                new CartaSeed("038", "Mega Chandelure ex", "Double Rare"),
                new CartaSeed("039", "Dhelmise", "Uncommon"),
                new CartaSeed("040", "Marshadow", "Rare"),
                new CartaSeed("041", "Annihilape", "Uncommon"),
                new CartaSeed("042", "Mankey", "Common"),
                new CartaSeed("043", "Primeape", "Common"),
                new CartaSeed("044", "Cranidos", "Common"),
                new CartaSeed("045", "Rampardos ex", "Double Rare"),
                new CartaSeed("046", "Drilbur", "Common"),
                new CartaSeed("047", "Koraidon", "Rare"),
                new CartaSeed("048", "Mega Darkrai ex", "Double Rare"),
                new CartaSeed("049", "Vullaby", "Common"),
                new CartaSeed("050", "Mandibuzz", "Uncommon"),
                new CartaSeed("051", "Inkay", "Common"),
                new CartaSeed("052", "Malamar", "Uncommon"),
                new CartaSeed("053", "Nickit", "Common"),
                new CartaSeed("054", "Thievul", "Uncommon"),
                new CartaSeed("055", "Morpeko ex", "Double Rare"),
                new CartaSeed("056", "Zarude", "Rare"),
                new CartaSeed("057", "Maschiff", "Common"),
                new CartaSeed("058", "Mabosstiff", "Uncommon"),
                new CartaSeed("059", "Chi-Yu", "Rare"),
                new CartaSeed("060", "Skarmory", "Uncommon"),
                new CartaSeed("061", "Shieldon", "Common"),
                new CartaSeed("062", "Bastiodon", "Rare"),
                new CartaSeed("063", "Bronzor", "Common"),
                new CartaSeed("064", "Bronzong", "Uncommon"),
                new CartaSeed("065", "Mega Excadrill ex", "Double Rare"),
                new CartaSeed("066", "Pikipek", "Common"),
                new CartaSeed("067", "Trumbeak", "Uncommon"),
                new CartaSeed("068", "Toucannon", "Common"),
                new CartaSeed("069", "Type: Null", "Common"),
                new CartaSeed("070", "Silvally", "Rare"),
                new CartaSeed("071", "Bombirdier", "Common"),
                new CartaSeed("072", "Antique Armor Fossil", "Common"),
                new CartaSeed("073", "Antique Skull Fossil", "Common"),
                new CartaSeed("074", "Backtrack Badge", "Uncommon"),
                new CartaSeed("075", "Dark Bell", "Uncommon"),
                new CartaSeed("076", "Fossil Quarry", "Uncommon"),
                new CartaSeed("077", "Gladion's Final Battle", "Common"),
                new CartaSeed("078", "Gwynn", "Common"),
                new CartaSeed("079", "Jett", "Uncommon"),
                new CartaSeed("080", "Misty's Vitality", "Common"),
                new CartaSeed("081", "Rust Syndicate Grunt", "Uncommon"),
                new CartaSeed("082", "Tremendous Bomb", "Double Rare"),
                new CartaSeed("083", "Shadowy Darkness Energy", "Uncommon"),
                new CartaSeed("084", "Voltaic Lightning Energy", "Rare"),
                new CartaSeed("085", "Fomantis", "Illustration Rare"),
                new CartaSeed("086", "Armarouge", "Illustration Rare"),
                new CartaSeed("087", "Goldeen", "Illustration Rare"),
                new CartaSeed("088", "Primarina", "Illustration Rare"),
                new CartaSeed("089", "Manectric", "Illustration Rare"),
                new CartaSeed("090", "Slowbro", "Illustration Rare"),
                new CartaSeed("091", "Dhelmise", "Illustration Rare"),
                new CartaSeed("092", "Thievul", "Illustration Rare"),
                new CartaSeed("093", "Bastiodon", "Illustration Rare"),
                new CartaSeed("094", "Toucannon", "Illustration Rare"),
                new CartaSeed("095", "Silvally", "Illustration Rare"),
                new CartaSeed("096", "Lurantis ex", "Ultra Rare"),
                new CartaSeed("097", "Wailord ex", "Ultra Rare"),
                new CartaSeed("098", "Mega Zeraora ex", "Ultra Rare"),
                new CartaSeed("099", "Mega Chandelure ex", "Ultra Rare"),
                new CartaSeed("100", "Rampardos ex", "Ultra Rare"),
                new CartaSeed("101", "Mega Darkrai ex", "Ultra Rare"),
                new CartaSeed("102", "Morpeko ex", "Ultra Rare"),
                new CartaSeed("103", "Mega Excadrill ex", "Ultra Rare"),
                new CartaSeed("104", "Brave Bangle", "Ultra Rare"),
                new CartaSeed("105", "Crushing Hammer", "Ultra Rare"),
                new CartaSeed("106", "Dark Bell", "Ultra Rare"),
                new CartaSeed("107", "Energy Switch", "Ultra Rare"),
                new CartaSeed("108", "Gladion's Final Battle", "Ultra Rare"),
                new CartaSeed("109", "Gwynn", "Ultra Rare"),
                new CartaSeed("110", "Iron Defender", "Ultra Rare"),
                new CartaSeed("111", "Misty's Vitality", "Ultra Rare"),
                new CartaSeed("112", "Rust Syndicate Grunt", "Ultra Rare"),
                new CartaSeed("113", "Tremendous Bomb", "Ultra Rare"),
                new CartaSeed("114", "Mega Zeraora ex", "Special Illustration Rare"),
                new CartaSeed("115", "Mega Chandelure ex", "Special Illustration Rare"),
                new CartaSeed("116", "Mega Darkrai ex", "Special Illustration Rare"),
                new CartaSeed("117", "Morpeko ex", "Special Illustration Rare"),
                new CartaSeed("118", "Gladion's Final Battle", "Special Illustration Rare"),
                new CartaSeed("119", "Gwynn", "Special Illustration Rare"),
                new CartaSeed("120", "Mega Darkrai ex", "Mega Hyper Rare"),
                new CartaSeed("MEP 082", "Miraidon (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 082-S", "Miraidon (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 083", "Slowbro (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 083-S", "Slowbro (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 084", "Dhelmise (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 084-S", "Dhelmise (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 085", "Bastiodon (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 085-S", "Bastiodon (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 086", "Slowpoke (Single Blister Pack)", "Promo"),
                new CartaSeed("MEP 087", "Binacle (3-Blister Pack)", "Promo"),
                new CartaSeed("MEP 088", "Zarude (Elite Trainer Box Promo)", "Promo"),
                new CartaSeed("MEP 088-PC", "Zarude (Pokémon Center ETB Promo)", "Promo"),
                new CartaSeed("MEP 089", "Mega Zeraora ex (Holo)", "Promo"),
                new CartaSeed("MEP 090", "Mega Darkrai ex (Holo)", "Promo"),
                new CartaSeed("VAR-012/084", "Armarouge (What's Your Favorite? Stamp Holo)", "Variant"),
                new CartaSeed("VAR-020/084", "Primarina (What's Your Favorite? Stamp Holo)", "Variant"),
                new CartaSeed("VAR-028/084", "Miraidon (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-035/084", "Spiritomb (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-040/084", "Marshadow (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-056/084-CH", "Zarude (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-056/084-WYF", "Zarude (What's Your Favorite? Stamp Holo)", "Variant"),
                new CartaSeed("VAR-059/084", "Chi-Yu (30th Celebration Stamp)", "Variant"),
                new CartaSeed("VAR-062/084", "Bastiodon (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-070/084", "Silvally (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-080/084-STF", "Misty's Vitality (2027 Regional Championships Staff Reverse Holo)", "Variant"),
                new CartaSeed("VAR-080/084-REG", "Misty's Vitality (2027 Regional Championships Reverse Holo)", "Variant"),
                new CartaSeed("VAR-084/084-NH", "Voltaic Lightning Energy (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-084/084-30TH", "Voltaic Lightning Energy (30th Celebration Stamp)", "Variant")
        ), "PITCH_BLACK", quantidadesPorColecao.get("Pitch Black"));

        inserirCartasColecao(agregado, deltaReign, List.of(
                new CartaSeed("001", "Heracross", "Common"),
                new CartaSeed("002", "Surskit", "Common"),
                new CartaSeed("003", "Masquerain", "Uncommon"),
                new CartaSeed("004", "Cacnea", "Common"),
                new CartaSeed("005", "Cacturne", "Rare"),
                new CartaSeed("006", "Combee", "Common"),
                new CartaSeed("007", "Vespiquen", "Uncommon"),
                new CartaSeed("008", "Shaymin", "Rare"),
                new CartaSeed("009", "Virizion", "Uncommon"),
                new CartaSeed("010", "Wimpod", "Common"),
                new CartaSeed("011", "Mega Golisopod ex", "Double Rare"),
                new CartaSeed("012", "Sprigatito", "Common"),
                new CartaSeed("013", "Floragato", "Uncommon"),
                new CartaSeed("014", "Meowscarada ex", "Double Rare"),
                new CartaSeed("015", "Smoliv", "Common"),
                new CartaSeed("016", "Dolliv", "Uncommon"),
                new CartaSeed("017", "Arboliva", "Rare"),
                new CartaSeed("018", "Growlithe", "Common"),
                new CartaSeed("019", "Arcanine", "Rare"),
                new CartaSeed("020", "Magmar", "Common"),
                new CartaSeed("021", "Magmortar", "Rare"),
                new CartaSeed("022", "Torkoal", "Common"),
                new CartaSeed("023", "Heat Rotom ex", "Double Rare"),
                new CartaSeed("024", "Heatmor", "Common"),
                new CartaSeed("025", "Mantine", "Common"),
                new CartaSeed("026", "Kyogre", "Rare"),
                new CartaSeed("027", "Frillish", "Common"),
                new CartaSeed("028", "Jellicent", "Uncommon"),
                new CartaSeed("029", "Wishiwashi ex", "Double Rare"),
                new CartaSeed("030", "Electabuzz", "Common"),
                new CartaSeed("031", "Electivire", "Uncommon"),
                new CartaSeed("032", "Jolteon", "Rare"),
                new CartaSeed("033", "Raikou ex", "Double Rare"),
                new CartaSeed("034", "Rotom", "Common"),
                new CartaSeed("035", "Thundurus", "Uncommon"),
                new CartaSeed("036", "Pincurchin", "Common"),
                new CartaSeed("037", "Pawmi", "Common"),
                new CartaSeed("038", "Pawmo", "Uncommon"),
                new CartaSeed("039", "Pawmot", "Rare"),
                new CartaSeed("040", "Wattrel", "Common"),
                new CartaSeed("041", "Kilowattrel", "Uncommon"),
                new CartaSeed("042", "Miraidon", "Rare"),
                new CartaSeed("043", "Drowzee", "Common"),
                new CartaSeed("044", "Hypno", "Uncommon"),
                new CartaSeed("045", "Giratina", "Rare"),
                new CartaSeed("046", "Golett", "Common"),
                new CartaSeed("047", "Mega Golurk ex", "Double Rare"),
                new CartaSeed("048", "Enamorus", "Rare"),
                new CartaSeed("049", "Sandshrew", "Common"),
                new CartaSeed("050", "Sandslash", "Uncommon"),
                new CartaSeed("051", "Onix", "Common"),
                new CartaSeed("052", "Steelix", "Rare"),
                new CartaSeed("053", "Groudon", "Rare"),
                new CartaSeed("054", "Landorus", "Uncommon"),
                new CartaSeed("055", "Nidoran", "Common"),
                new CartaSeed("056", "Nidorina", "Uncommon"),
                new CartaSeed("057", "Nidoqueen", "Rare"),
                new CartaSeed("058", "Spinarak", "Common"),
                new CartaSeed("059", "Ariados", "Uncommon"),
                new CartaSeed("060", "Sableye", "Common"),
                new CartaSeed("061", "Carvanha", "Common"),
                new CartaSeed("062", "Sharpedo", "Uncommon"),
                new CartaSeed("063", "Darkrai", "Rare"),
                new CartaSeed("064", "Purrloin", "Common"),
                new CartaSeed("065", "Liepard", "Uncommon"),
                new CartaSeed("066", "Zorua", "Common"),
                new CartaSeed("067", "Zoroark ex", "Double Rare"),
                new CartaSeed("068", "Inkay", "Common"),
                new CartaSeed("069", "Mega Malamar ex", "Double Rare"),
                new CartaSeed("070", "Morpeko", "Uncommon"),
                new CartaSeed("071", "Zarude", "Rare"),
                new CartaSeed("072", "Druddigon", "Uncommon"),
                new CartaSeed("073", "Jangmo-o", "Common"),
                new CartaSeed("074", "Hakamo-o", "Uncommon"),
                new CartaSeed("075", "Kommo-o", "Rare"),
                new CartaSeed("076", "Cyclizar", "Common"),
                new CartaSeed("077", "Tauros", "Common"),
                new CartaSeed("078", "Eevee", "Common"),
                new CartaSeed("079", "Delibird", "Common"),
                new CartaSeed("080", "Azurill", "Common"),
                new CartaSeed("081", "Swablu", "Common"),
                new CartaSeed("082", "Altaria", "Rare"),
                new CartaSeed("083", "Kecleon", "Common"),
                new CartaSeed("084", "Mega Rayquaza ex", "Double Rare"),
                new CartaSeed("085", "Tornadus", "Uncommon"),
                new CartaSeed("086", "Fletchling", "Common"),
                new CartaSeed("087", "Fletchinder", "Uncommon"),
                new CartaSeed("088", "Talonflame ex", "Double Rare"),
                new CartaSeed("089", "Aarune", "Uncommon"),
                new CartaSeed("090", "Adventure Lantern", "Uncommon"),
                new CartaSeed("091", "Custom Vest", "Uncommon"),
                new CartaSeed("092", "Emcee's Hype", "Common"),
                new CartaSeed("093", "Grisham", "Uncommon"),
                new CartaSeed("094", "Legendary Pyroduct", "Uncommon"),
                new CartaSeed("095", "Legendary Pyroduct", "Uncommon"),
                new CartaSeed("096", "Legendary Summit", "Uncommon"),
                new CartaSeed("097", "Legendary Summit", "Uncommon"),
                new CartaSeed("098", "Legendary Trench", "Uncommon"),
                new CartaSeed("099", "Legendary Trench", "Uncommon"),
                new CartaSeed("100", "Mega Rayquaza Cap", "Uncommon"),
                new CartaSeed("101", "Tasty Rice Ball", "Common"),
                new CartaSeed("102", "Tate & Liza's Training", "Uncommon"),
                new CartaSeed("103", "Zinnia's Trust", "Uncommon"),
                new CartaSeed("104", "Masquerain", "Illustration Rare"),
                new CartaSeed("105", "Sprigatito", "Illustration Rare"),
                new CartaSeed("106", "Growlithe", "Illustration Rare"),
                new CartaSeed("107", "Magmortar", "Illustration Rare"),
                new CartaSeed("108", "Electivire", "Illustration Rare"),
                new CartaSeed("109", "Pincurchin", "Illustration Rare"),
                new CartaSeed("110", "Enamorus", "Illustration Rare"),
                new CartaSeed("111", "Groudon", "Illustration Rare"),
                new CartaSeed("112", "Zorua", "Illustration Rare"),
                new CartaSeed("113", "Inkay", "Illustration Rare"),
                new CartaSeed("114", "Eevee", "Illustration Rare"),
                new CartaSeed("115", "Azurill", "Illustration Rare"),
                new CartaSeed("116", "Altaria", "Illustration Rare"),
                new CartaSeed("117", "Kecleon", "Illustration Rare"),
                new CartaSeed("118", "Mega Golisopod ex", "Ultra Rare"),
                new CartaSeed("119", "Heat Rotom ex", "Ultra Rare"),
                new CartaSeed("120", "Wishiwashi ex", "Ultra Rare"),
                new CartaSeed("121", "Raikou ex", "Ultra Rare"),
                new CartaSeed("122", "Mega Golurk ex", "Ultra Rare"),
                new CartaSeed("123", "Mega Malamar ex", "Ultra Rare"),
                new CartaSeed("124", "Talonflame ex", "Ultra Rare"),
                new CartaSeed("125", "Aarune", "Ultra Rare"),
                new CartaSeed("126", "Adventure Lantern", "Ultra Rare"),
                new CartaSeed("127", "Custom Vest", "Ultra Rare"),
                new CartaSeed("128", "Emcee's Hype", "Ultra Rare"),
                new CartaSeed("129", "Pokémon Catcher", "Ultra Rare"),
                new CartaSeed("130", "Tate & Liza's Training", "Ultra Rare"),
                new CartaSeed("131", "Zinnia's Trust", "Ultra Rare"),
                new CartaSeed("132", "Bubbly Water Energy", "Ultra Rare"),
                new CartaSeed("133", "Growing Grass Energy", "Ultra Rare"),
                new CartaSeed("134", "Nitro Fire Energy", "Ultra Rare"),
                new CartaSeed("135", "Mega Golisopod ex", "Special Illustration Rare"),
                new CartaSeed("136", "Raikou ex", "Special Illustration Rare"),
                new CartaSeed("137", "Mega Golurk ex", "Special Illustration Rare"),
                new CartaSeed("138", "Mega Rayquaza ex", "Special Illustration Rare"),
                new CartaSeed("139", "Aarune", "Special Illustration Rare"),
                new CartaSeed("140", "Zinnia's Trust", "Special Illustration Rare"),
                new CartaSeed("141", "Mega Rayquaza ex", "Mega Hyper Rare"),
                new CartaSeed("MEP 111", "Masquerain (Promo)", "Promo"),
                new CartaSeed("MEP 111-S", "Masquerain (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 112", "Magmortar (Promo)", "Promo"),
                new CartaSeed("MEP 112-S", "Magmortar (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 113", "Enamorus (Promo)", "Promo"),
                new CartaSeed("MEP 113-PC", "Enamorus (Pokémon Center Stamped Promo)", "Promo"),
                new CartaSeed("MEP 113-S", "Enamorus (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 114", "Kommo-o (Promo)", "Promo"),
                new CartaSeed("MEP 114-S", "Kommo-o (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 115", "Spritzee (Promo)", "Promo"),
                new CartaSeed("MEP 116", "Seel (Promo)", "Promo"),
                new CartaSeed("MEP 117", "Kyogre (Promo)", "Promo"),
                new CartaSeed("MEP 118", "Mega Rayquaza ex (Promo)", "Promo"),
                new CartaSeed("VAR-021/103", "Magmortar (Non Holo)", "Variant"),
                new CartaSeed("VAR-026/103", "Kyogre (Holo)", "Variant"),
                new CartaSeed("VAR-045/103-PP", "Giratina (Professor Program Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-045/103-H", "Giratina (Holo)", "Variant"),
                new CartaSeed("VAR-053/103", "Groudon (Holo)", "Variant"),
                new CartaSeed("VAR-075/103", "Kommo-o (Non Holo)", "Variant"),
                new CartaSeed("VAR-090/103", "Adventure Lantern (Holo)", "Variant"),
                new CartaSeed("VAR-100/103", "Mega Rayquaza Cap (What's Your Favorite? Stamped)", "Variant"),
                new CartaSeed("VAR-102/103", "Tate & Liza's Training (What's Your Favorite? Stamped)", "Variant"),
                new CartaSeed("VAR-103/103", "Zinnia's Trust (What's Your Favorite? Stamped)", "Variant")
        ), "DELTA_REIGN", quantidadesPorColecao.get("Delta Reign"));

        inserirCartasCompletas(agregado, celebration30th, List.of(
                new CartaCompletaSeed("001", "Exeggcute", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("002", "Alolan Exeggutor", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("003", "Volbeat", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("004", "Illumise", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("005", "Tropius", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("006", "Cherubi", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("007", "Cherrim", "Uncommon", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("008", "Vivillon", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("009", "Vulpix", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("010", "Ninetales", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("011", "Moltres", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("012", "Ho-Oh", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("013", "Victini", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("014", "Reshiram", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("015", "Fuecoco ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("016", "Slowpoke", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("017", "Lapras", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("018", "Articuno", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("019", "Kyogre", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("020", "Palkia", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("021", "Greninja ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("022", "Wishiwashi", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("023", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("024", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("025", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("026", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("027", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("028", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("029", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("030", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("031", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("032", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("033", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("034", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("035", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("036", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("037", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("038", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("039", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("040", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("041", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("042", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("043", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("044", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("045", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("046", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("047", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("048", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("049", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("050", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("051", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("052", "Pikachu", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("053", "Pikachu ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("054", "Pikachu ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("055", "Zapdos", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("056", "Zekrom", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("057", "Zeraora", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("058", "Toxel", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("059", "Toxtricity", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("060", "Toxtricity", "Uncommon", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("061", "Morpeko", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("062", "Miraidon", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("063", "Mewtwo", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("064", "Mewtwo ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("065", "Mew", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("066", "Mew ex", "Double Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("067", "Marill", "Common", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("068", "Azumarill", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("069", "Espeon", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("070", "Espeon ex", "Double Rare", "EN", "NM", "STANDARD", 3, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("071", "Sylveon ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("072", "Unown", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("073", "Drifloon", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("074", "Cresselia", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("075", "Chandelure", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("076", "Xerneas", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("077", "Comfey", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("078", "Cosmog", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("079", "Cosmoem", "Uncommon", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("080", "Lunala", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("081", "Gimmighoul", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("082", "Groudon", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("083", "Lucario", "Common", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("084", "Seismitoad", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("085", "Lycanroc", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("086", "Koraidon", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("087", "Nidoran", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("088", "Nidorina", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("089", "Alolan Meowth", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("090", "Gengar ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("091", "Umbreon", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("092", "Umbreon ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("093", "Murkrow", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("094", "Scraggy", "Common", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("095", "Zorua", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("096", "Zoroark", "Uncommon", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("097", "Deino", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("098", "Zweilous", "Uncommon", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("099", "Hydreigon", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("100", "Yveltal", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("101", "Galarian Meowth", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("102", "Jirachi ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("103", "Dialga", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("104", "Ferrothorn", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("105", "Solgaleo", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("106", "Zacian", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("107", "Zamazenta", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("108", "Gholdengo", "Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("109", "Salamence ex", "Double Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("110", "Jangmo-o", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("111", "Hakamo-o", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("112", "Kommo-o", "Uncommon", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("113", "Meowth", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("114", "Kangaskhan", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("114", "Kangaskhan", "Variant", "EN", "NM", "PARALLEL", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("115", "Ditto", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("116", "Eevee", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("116", "Eevee", "Variant", "EN", "NM", "PARALLEL", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("117", "Eevee", "Variant", "EN", "NM", "PARALLEL", 3, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("117", "Eevee", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("118", "Eevee", "Variant", "EN", "NM", "PARALLEL", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("118", "Eevee", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("119", "Snorlax", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("120", "Igglybuff", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("121", "Lugia", "Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("122", "Hisuian Zorua", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("123", "Hisuian Zoroark", "Uncommon", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("124", "Minior", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("125", "Maushold", "Common", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("126", "Poké Pad", "Variant", "EN", "NM", "PARALLEL", 4, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("126", "Poké Pad", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("127", "Switch", "Variant", "EN", "NM", "PARALLEL", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("127", "Switch", "Common", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("128", "Ultra Ball", "Common", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("128", "Ultra Ball", "Variant", "EN", "NM", "PARALLEL", 3, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("129", "Alolan Exeggutor", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("130", "Moltres", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("131", "Lapras", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("132", "Articuno", "Illustration Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("133", "Zapdos", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("134", "Toxtricity", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("135", "Morpeko", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("136", "Drifloon", "Illustration Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("137", "Chandelure", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("138", "Lycanroc", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("139", "Alolan Meowth", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("140", "Scraggy", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("141", "Galarian Meowth", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("142", "Gholdengo", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("143", "Kommo-o", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("144", "Meowth", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("145", "Hisuian Zorua", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("146", "Maushold", "Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("147", "Fuecoco ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("148", "Greninja ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("149", "Pikachu ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("150", "Pikachu ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("151", "Mewtwo ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("152", "Mew ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("153", "Sylveon ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("154", "Gengar ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("155", "Jirachi ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("156", "Salamence ex", "Special Illustration Rare", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("157", "Mewtwo ex", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("158", "Mew ex", null, "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-001", "Pikachu", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-002", "Charizard", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-003", "Misty", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-004", "Erika's Jigglypuff", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-005", "Sneasel", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-006", "Shining Celebi", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-007", "Lugia", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-008", "Delcatty", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-009", "Dark Tyranitar", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-010", "Scizor ex", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-011", "Metagross", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-012", "Palkia LV.X", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-013", "Uxie", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-014", "Crobat G", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-015", "Gengar", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-016", "Darkrai & Cresselia LEGEND", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-017", "Darkrai & Cresselia LEGEND", "Classic Collection", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-018", "N", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-019", "Rayquaza EX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-020", "Genesect EX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-021", "M Gardevoir EX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-022", "Greninja BREAK", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-023", "Solgaleo GX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-024", "Buzzwole GX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-025", "Pikachu & Zekrom GX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-026", "Zacian V", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-027", "Raikou", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-028", "Mew VMAX", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-029", "Arceus VSTAR", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("CC-030", "Magikarp", "Classic Collection", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 002", "Basic Fire Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 004", "Basic Lightning Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 005", "Basic Psychic Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 007", "Basic Darkness Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 009", "Basic Grass Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 010", "Basic Fire Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 011", "Basic Water Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 012", "Basic Lightning Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 013", "Basic Psychic Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 014", "Basic Fighting Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 015", "Basic Darkness Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEE 016", "Basic Metal Energy (Holo)", "Holo Energy", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 037", "Bulbasaur (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 038", "Charmander (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 039", "Squirtle (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 040", "Turtwig (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 041", "Chimchar (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 042", "Piplup (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 043", "Rowlet (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 044", "Litten (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 045", "Popplio (First Partner Series 1)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 046", "Chikorita (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 047", "Cyndaquil (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 048", "Totodile (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 049", "Snivy (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 050", "Tepig (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 051", "Oshawott (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 052", "Grookey (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 053", "Scorbunny (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 054", "Sobble (First Partner Series 2)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 055", "Treecko (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 056", "Torchic (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 057", "Mudkip (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 058", "Chespin (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 059", "Fennekin (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 060", "Froakie (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 061", "Sprigatito (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 062", "Quaxly (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 063", "Fuecoco (First Partner Series 3)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 094", "Alolan Exeggutor (Tech Sticker Collection)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 095", "Lucario (Tech Sticker Collection)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 096", "Moltres (Poster Collection)", "Promo", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 097", "Articuno (Poster Collection)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 098", "Zapdos (Poster Collection)", "Promo", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 099", "Greninja ex (Greninja ex Box)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 099-J", "Greninja ex (Jumbo 30th Anniversary)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 100", "Sylveon ex (Sylveon ex Box)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 100-J", "Sylveon ex (Jumbo 30th Anniversary)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 101", "Nidorina (Elite Trainer Box)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 101-PC", "Nidorina (Pokémon Center ETB Promo)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 102", "Victini (Espeon ex Battle Deck)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 103", "Zeraora (Umbreon ex Battle Deck)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 104", "Mewtwo (Figure Collection Mewtwo)", "Promo", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 104-J", "Mewtwo (Jumbo 30th Anniversary)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 105", "Mew (Figure Collection Mew)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 105-J", "Mew (Jumbo 30th Anniversary)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 106", "Ditto (Ditto Premium Collection)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 107", "Pikachu ex (Espeon UPC)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 108", "Espeon ex (Espeon UPC)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 109", "Pikachu ex (Umbreon UPC)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("MEP 110", "Umbreon ex (Umbreon UPC)", "Promo", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-001/132", "Bulbasaur (Variant)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-011/086", "Fennekin (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 3, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-012/084", "Armarouge (Pokémon Day Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-012/086", "Braixen (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-013/086", "Delphox (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-014/094", "Moltres (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-020/084", "Primarina (Pokémon Day Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-026/103", "Kyogre (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-030/086", "Emolga (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-045/094", "Zacian (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 1, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-045/103", "Giratina (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-051/162", "Pikachu (Variant)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-053/103", "Groudon (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-056/084", "Zarude (Pokémon Day Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-057/128", "Zeraora (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-059/084", "Chi-Yu (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-063/128", "Mewtwo (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-067/094", "Toxel (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-068/094", "Toxtricity (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-079/086", "Air Balloon (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-084/084", "Voltaic Lightning Energy (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-084/086-HL", "Hilda (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-084/086-PK", "Pokégear 3.0 (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-084/088", "Rosa's Encouragement (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-087/094", "Dawn (Reverse Holo)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-088/132", "Yveltal (What's Your Favorite?)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-119/132", "Lillie's Determination (What's Your Favorite?)", "Variant", "EN", "NM", "STANDARD", 4, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-125", "Rare Candy", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-146/159", "Brock's Scouting (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 0, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-149/159", "Iris's Fighting Spirit (30th Celebration Stamp)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-183/217", "Boss's Orders (Corbeau) (Cosmos Holo)", "Variant", "EN", "NM", "STANDARD", 3, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-184/217", "Buddy-Buddy Poffin (What's Your Favorite?)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null),
                new CartaCompletaSeed("VAR-196/217", "Night Stretcher (What's Your Favorite?)", "Variant", "EN", "NM", "STANDARD", 2, new BigDecimal("0.00"), null, null)
        ));

        inserirCartasColecao(agregado, obsidianFlames, List.of(
                new CartaSeed("001", "Oddish", "Common"),
                new CartaSeed("002", "Gloom", "Common"),
                new CartaSeed("003", "Bellossom", "Uncommon"),
                new CartaSeed("004", "Scyther", "Common"),
                new CartaSeed("005", "Shuckle", "Common"),
                new CartaSeed("006", "Surskit", "Common"),
                new CartaSeed("007", "Masquerain", "Uncommon"),
                new CartaSeed("008", "Combee", "Common"),
                new CartaSeed("009", "Foongus", "Common"),
                new CartaSeed("010", "Amoonguss", "Uncommon"),
                new CartaSeed("011", "Phantump", "Common"),
                new CartaSeed("012", "Trevenant", "Uncommon"),
                new CartaSeed("013", "Rowlet", "Common"),
                new CartaSeed("014", "Dartrix", "Uncommon"),
                new CartaSeed("015", "Decidueye ex", "Double Rare"),
                new CartaSeed("016", "Bounsweet", "Common"),
                new CartaSeed("017", "Steenee", "Common"),
                new CartaSeed("018", "Tsareena", "Uncommon"),
                new CartaSeed("019", "Smoliv", "Common"),
                new CartaSeed("020", "Dolliv", "Common"),
                new CartaSeed("021", "Arboliva", "Uncommon"),
                new CartaSeed("022", "Toedscruel ex", "Double Rare"),
                new CartaSeed("023", "Capsakid", "Common"),
                new CartaSeed("024", "Capsakid", "Common"),
                new CartaSeed("025", "Scovillain", "Rare"),
                new CartaSeed("026", "Charmander", "Common"),
                new CartaSeed("027", "Charmeleon", "Common"),
                new CartaSeed("028", "Vulpix", "Common"),
                new CartaSeed("029", "Ninetales", "Uncommon"),
                new CartaSeed("030", "Entei", "Rare"),
                new CartaSeed("031", "Numel", "Common"),
                new CartaSeed("032", "Camerupt", "Uncommon"),
                new CartaSeed("033", "Victini ex", "Double Rare"),
                new CartaSeed("034", "Darumaka", "Common"),
                new CartaSeed("035", "Darmanitan", "Uncommon"),
                new CartaSeed("036", "Litwick", "Common"),
                new CartaSeed("037", "Lampent", "Uncommon"),
                new CartaSeed("038", "Chandelure", "Rare"),
                new CartaSeed("039", "Heatmor", "Common"),
                new CartaSeed("040", "Larvesta", "Common"),
                new CartaSeed("041", "Volcarona", "Uncommon"),
                new CartaSeed("042", "Eiscue ex", "Double Rare"),
                new CartaSeed("043", "Charcadet", "Common"),
                new CartaSeed("044", "Armarouge", "Uncommon"),
                new CartaSeed("045", "Lapras", "Common"),
                new CartaSeed("046", "Carvanha", "Common"),
                new CartaSeed("047", "Sharpedo", "Uncommon"),
                new CartaSeed("048", "Buizel", "Common"),
                new CartaSeed("049", "Floatzel", "Uncommon"),
                new CartaSeed("050", "Tympole", "Common"),
                new CartaSeed("051", "Palpitoad", "Common"),
                new CartaSeed("052", "Seismitoad", "Uncommon"),
                new CartaSeed("053", "Cubchoo", "Common"),
                new CartaSeed("054", "Beartic", "Uncommon"),
                new CartaSeed("055", "Cryogonal", "Common"),
                new CartaSeed("056", "Froakie", "Common"),
                new CartaSeed("057", "Frogadier", "Uncommon"),
                new CartaSeed("058", "Wiglett", "Common"),
                new CartaSeed("059", "Wugtrio", "Uncommon"),
                new CartaSeed("060", "Finizen", "Common"),
                new CartaSeed("061", "Finizen", "Common"),
                new CartaSeed("062", "Palafin", "Rare"),
                new CartaSeed("063", "Magnemite", "Common"),
                new CartaSeed("064", "Magneton", "Common"),
                new CartaSeed("065", "Magnezone", "Uncommon"),
                new CartaSeed("066", "Tyranitar ex", "Double Rare"),
                new CartaSeed("067", "Tynamo", "Common"),
                new CartaSeed("068", "Eelektrik", "Common"),
                new CartaSeed("069", "Eelektross", "Uncommon"),
                new CartaSeed("070", "Thundurus", "Rare"),
                new CartaSeed("071", "Toxel", "Common"),
                new CartaSeed("072", "Toxtricity", "Rare"),
                new CartaSeed("073", "Pawmot ex", "Double Rare"),
                new CartaSeed("074", "Tadbulb", "Common"),
                new CartaSeed("075", "Tadbulb", "Common"),
                new CartaSeed("076", "Tadbulb", "Common"),
                new CartaSeed("077", "Bellibolt", "Common"),
                new CartaSeed("078", "Bellibolt", "Uncommon"),
                new CartaSeed("079", "Miraidon ex", "Double Rare"),
                new CartaSeed("080", "Cleffa", "Common"),
                new CartaSeed("081", "Clefairy", "Common"),
                new CartaSeed("082", "Clefable ex", "Double Rare"),
                new CartaSeed("083", "Togepi", "Common"),
                new CartaSeed("084", "Togetic", "Common"),
                new CartaSeed("085", "Togekiss", "Rare"),
                new CartaSeed("086", "Espeon", "Rare"),
                new CartaSeed("087", "Snubbull", "Common"),
                new CartaSeed("088", "Granbull", "Uncommon"),
                new CartaSeed("089", "Mawile", "Common"),
                new CartaSeed("090", "Spoink", "Common"),
                new CartaSeed("091", "Grumpig", "Uncommon"),
                new CartaSeed("092", "Lunatone", "Common"),
                new CartaSeed("093", "Solrock", "Common"),
                new CartaSeed("094", "Baltoy", "Common"),
                new CartaSeed("095", "Claydol", "Rare"),
                new CartaSeed("096", "Vespiquen ex", "Double Rare"),
                new CartaSeed("097", "Sinistea", "Common"),
                new CartaSeed("098", "Polteageist", "Uncommon"),
                new CartaSeed("099", "Greavard", "Common"),
                new CartaSeed("100", "Greavard", "Common"),
                new CartaSeed("101", "Houndstone", "Uncommon"),
                new CartaSeed("102", "Houndstone ex", "Double Rare"),
                new CartaSeed("103", "Diglett", "Common"),
                new CartaSeed("104", "Dugtrio", "Uncommon"),
                new CartaSeed("105", "Larvitar", "Common"),
                new CartaSeed("106", "Pupitar", "Common"),
                new CartaSeed("107", "Nosepass", "Common"),
                new CartaSeed("108", "Barboach", "Common"),
                new CartaSeed("109", "Whiscash", "Uncommon"),
                new CartaSeed("110", "Bonsly", "Common"),
                new CartaSeed("111", "Drilbur", "Common"),
                new CartaSeed("112", "Stunfisk", "Common"),
                new CartaSeed("113", "Diggersby", "Uncommon"),
                new CartaSeed("114", "Crabrawler", "Common"),
                new CartaSeed("115", "Crabominable", "Uncommon"),
                new CartaSeed("116", "Rockruff", "Common"),
                new CartaSeed("117", "Lycanroc", "Uncommon"),
                new CartaSeed("118", "Toedscool", "Common"),
                new CartaSeed("119", "Toedscruel", "Uncommon"),
                new CartaSeed("120", "Klawf ex", "Double Rare"),
                new CartaSeed("121", "Glimmet", "Common"),
                new CartaSeed("122", "Glimmet", "Common"),
                new CartaSeed("123", "Glimmora ex", "Double Rare"),
                new CartaSeed("124", "Koraidon ex", "Double Rare"),
                new CartaSeed("125", "Charizard ex", "Double Rare"),
                new CartaSeed("126", "Paldean Wooper", "Common"),
                new CartaSeed("127", "Paldean Wooper", "Common"),
                new CartaSeed("128", "Paldean Clodsire", "Uncommon"),
                new CartaSeed("129", "Paldean Clodsire", "Uncommon"),
                new CartaSeed("130", "Umbreon", "Rare"),
                new CartaSeed("131", "Houndour", "Common"),
                new CartaSeed("132", "Houndour", "Common"),
                new CartaSeed("133", "Houndoom", "Uncommon"),
                new CartaSeed("134", "Houndoom ex", "Double Rare"),
                new CartaSeed("135", "Absol ex", "Double Rare"),
                new CartaSeed("136", "Darkrai", "Rare"),
                new CartaSeed("137", "Inkay", "Common"),
                new CartaSeed("138", "Malamar", "Uncommon"),
                new CartaSeed("139", "Salandit", "Common"),
                new CartaSeed("140", "Salazzle", "Uncommon"),
                new CartaSeed("141", "Scizor", "Rare"),
                new CartaSeed("142", "Skarmory", "Common"),
                new CartaSeed("143", "Mawile", "Uncommon"),
                new CartaSeed("144", "Bronzor", "Common"),
                new CartaSeed("145", "Bronzong", "Uncommon"),
                new CartaSeed("146", "Probopass", "Uncommon"),
                new CartaSeed("147", "Excadrill", "Rare"),
                new CartaSeed("148", "Pawniard", "Common"),
                new CartaSeed("149", "Bisharp", "Uncommon"),
                new CartaSeed("150", "Kingambit", "Rare"),
                new CartaSeed("151", "Togedemaru", "Common"),
                new CartaSeed("152", "Meltan", "Common"),
                new CartaSeed("153", "Melmetal ex", "Double Rare"),
                new CartaSeed("154", "Varoom", "Common"),
                new CartaSeed("155", "Varoom", "Common"),
                new CartaSeed("156", "Revavroom ex", "Double Rare"),
                new CartaSeed("157", "Dratini", "Common"),
                new CartaSeed("158", "Dragonair", "Uncommon"),
                new CartaSeed("159", "Dragonite ex", "Double Rare"),
                new CartaSeed("160", "Altaria", "Uncommon"),
                new CartaSeed("161", "Drampa", "Uncommon"),
                new CartaSeed("162", "Pidgey", "Common"),
                new CartaSeed("163", "Pidgeotto", "Common"),
                new CartaSeed("164", "Pidgeot ex", "Double Rare"),
                new CartaSeed("165", "Eevee", "Common"),
                new CartaSeed("166", "Kangaskhan", "Common"),
                new CartaSeed("167", "Zigzagoon", "Common"),
                new CartaSeed("168", "Linoone", "Uncommon"),
                new CartaSeed("169", "Swablu", "Common"),
                new CartaSeed("170", "Lillipup", "Common"),
                new CartaSeed("171", "Herdier", "Common"),
                new CartaSeed("172", "Stoutland", "Uncommon"),
                new CartaSeed("173", "Audino", "Uncommon"),
                new CartaSeed("174", "Bouffalant", "Uncommon"),
                new CartaSeed("175", "Bunnelby", "Common"),
                new CartaSeed("176", "Yungoos", "Common"),
                new CartaSeed("177", "Gumshoos", "Uncommon"),
                new CartaSeed("178", "Skwovet", "Common"),
                new CartaSeed("179", "Greedent ex", "Double Rare"),
                new CartaSeed("180", "Lechonk", "Common"),
                new CartaSeed("181", "Lechonk", "Common"),
                new CartaSeed("182", "Lechonk", "Common"),
                new CartaSeed("183", "Oinkologne", "Uncommon"),
                new CartaSeed("184", "Oinkologne", "Uncommon"),
                new CartaSeed("185", "Flamigo", "Uncommon"),
                new CartaSeed("186", "Arven", "Uncommon"),
                new CartaSeed("187", "Brassius", "Uncommon"),
                new CartaSeed("188", "Geeta", "Uncommon"),
                new CartaSeed("189", "Letter of Encouragement", "Uncommon"),
                new CartaSeed("190", "Ortega", "Uncommon"),
                new CartaSeed("191", "Patrol Cap", "Uncommon"),
                new CartaSeed("192", "Pokémon League Headquarters", "Uncommon"),
                new CartaSeed("193", "Poppy", "Uncommon"),
                new CartaSeed("194", "Ryme", "Uncommon"),
                new CartaSeed("195", "Team Star Grunt", "Common"),
                new CartaSeed("196", "Town Store", "Uncommon"),
                new CartaSeed("197", "Vengeful Punch", "Uncommon"),
                new CartaSeed("198", "Gloom", "Illustration Rare"),
                new CartaSeed("199", "Ninetales", "Illustration Rare"),
                new CartaSeed("200", "Palafin", "Illustration Rare"),
                new CartaSeed("201", "Bellibolt", "Illustration Rare"),
                new CartaSeed("202", "Cleffa", "Illustration Rare"),
                new CartaSeed("203", "Larvitar", "Illustration Rare"),
                new CartaSeed("204", "Houndour", "Illustration Rare"),
                new CartaSeed("205", "Scizor", "Illustration Rare"),
                new CartaSeed("206", "Varoom", "Illustration Rare"),
                new CartaSeed("207", "Pidgey", "Illustration Rare"),
                new CartaSeed("208", "Pidgeotto", "Illustration Rare"),
                new CartaSeed("209", "Lechonk", "Illustration Rare"),
                new CartaSeed("210", "Eiscue ex", "Ultra Rare"),
                new CartaSeed("211", "Tyranitar ex", "Ultra Rare"),
                new CartaSeed("212", "Vespiquen ex", "Ultra Rare"),
                new CartaSeed("213", "Glimmora ex", "Ultra Rare"),
                new CartaSeed("214", "Absol ex", "Ultra Rare"),
                new CartaSeed("215", "Charizard ex", "Ultra Rare"),
                new CartaSeed("216", "Revavroom ex", "Ultra Rare"),
                new CartaSeed("217", "Pidgeot ex", "Ultra Rare"),
                new CartaSeed("218", "Geeta", "Ultra Rare"),
                new CartaSeed("219", "Ortega", "Ultra Rare"),
                new CartaSeed("220", "Poppy", "Ultra Rare"),
                new CartaSeed("221", "Ryme", "Ultra Rare"),
                new CartaSeed("222", "Eiscue ex", "Special Illustration Rare"),
                new CartaSeed("223", "Charizard ex", "Special Illustration Rare"),
                new CartaSeed("224", "Revavroom ex", "Special Illustration Rare"),
                new CartaSeed("225", "Pidgeot ex", "Special Illustration Rare"),
                new CartaSeed("226", "Geeta", "Special Illustration Rare"),
                new CartaSeed("227", "Poppy", "Special Illustration Rare"),
                new CartaSeed("228", "Charizard ex", "Hyper Rare"),
                new CartaSeed("229", "Artazon", "Hyper Rare"),
                new CartaSeed("230", "Basic Fire Energy", "Hyper Rare"),
                new CartaSeed("SVP 36", "Palafin (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("SVP 36-S", "Palafin (Staff Stamped Promo)", "Promo"),
                new CartaSeed("SVP 37", "Cleffa (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("SVP 37-S", "Cleffa (Staff Stamped Promo)", "Promo"),
                new CartaSeed("SVP 38", "Togekiss (3-Pack Blister Cosmos Holo)", "Promo"),
                new CartaSeed("SVP 38-HD", "Togekiss (3-Pack Blister HD Holo)", "Promo"),
                new CartaSeed("SVP 39", "Mawile (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("SVP 39-S", "Mawile (Staff Stamped Promo)", "Promo"),
                new CartaSeed("SVP 40", "Pawmi (Single Pack Blister)", "Promo"),
                new CartaSeed("SVP 41", "Paldean Wooper (Single Pack Blister)", "Promo"),
                new CartaSeed("SVP 42", "Houndstone (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("SVP 42-CH", "Houndstone (3-Pack Blister Cosmos Holo)", "Promo"),
                new CartaSeed("SVP 42-HD", "Houndstone (3-Pack Blister HD Holo)", "Promo"),
                new CartaSeed("SVP 43", "Eevee (3-Pack Blister Cosmos Holo)", "Promo"),
                new CartaSeed("SVP 43-HD", "Eevee (3-Pack Blister HD Holo)", "Promo"),
                new CartaSeed("SVP 44", "Charmander (Elite Trainer Box Promo)", "Promo"),
                new CartaSeed("SVP 44-PC", "Charmander (Pokémon Center ETB Promo)", "Promo"),
                new CartaSeed("VAR-013/197", "Rowlet (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-014/197", "Dartrix (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-015/197", "Decidueye ex (Jumbo)", "Variant"),
                new CartaSeed("VAR-016/197", "Bounsweet (Obsidian Flames Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-017/197", "Steenee (Play! Pokémon Stamp Prize Pack Series Four)", "Variant"),
                new CartaSeed("VAR-022/197-PP", "Toedscruel ex (Play! Pokémon Stamp Prize Pack Series Four)", "Variant"),
                new CartaSeed("VAR-022/197-GYM", "Toedscruel ex (Pokémon TCG Gym Stamp)", "Variant"),
                new CartaSeed("VAR-025/197", "Scovillain (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-026/197", "Charmander (Charizard ex Premium Collection Mirage Holo)", "Variant"),
                new CartaSeed("VAR-027/197", "Charmeleon (Charizard ex Premium Collection Mirage Holo)", "Variant"),
                new CartaSeed("VAR-040/197-PP", "Larvesta (Play! Pokémon Stamp Prize Pack Series 4-6)", "Variant"),
                new CartaSeed("VAR-040/197-BA31", "Larvesta (Battle Academy 2024 Armarouge Deck #31 Stamp)", "Variant"),
                new CartaSeed("VAR-040/197-BA44", "Larvesta (Battle Academy 2024 Armarouge Deck #44 Stamp)", "Variant"),
                new CartaSeed("VAR-040/197-BA46", "Larvesta (Battle Academy 2024 Armarouge Deck #46 Stamp)", "Variant"),
                new CartaSeed("VAR-041/197", "Volcarona (Holiday Calendar 2024 Snowflake Symbol)", "Variant"),
                new CartaSeed("VAR-042/197", "Eiscue ex (Jumbo Obsidian Flames Stamp)", "Variant"),
                new CartaSeed("VAR-056/197-EB", "Froakie (EB Games Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-056/197-OBF", "Froakie (Obsidian Flames Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-056/197-GS", "Froakie (GameStop Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-056/197-CH", "Froakie (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-056/197-TOT", "Froakie (Trick or Trade 2024 Stamp)", "Variant"),
                new CartaSeed("VAR-057/197", "Frogadier (Trick or Trade 2024 Stamp)", "Variant"),
                new CartaSeed("VAR-062/197-TOT", "Palafin (Trick or Trade 2024 Stamp)", "Variant"),
                new CartaSeed("VAR-062/197-CH", "Palafin (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-062/197-PP", "Palafin (Play! Pokémon Stamp Prize Pack Series Four)", "Variant"),
                new CartaSeed("VAR-062/197-TOTCH", "Palafin (Trick or Trade 2024 Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-066/197", "Tyranitar ex (Jumbo)", "Variant"),
                new CartaSeed("VAR-072/197", "Toxtricity (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-085/197-NH", "Togekiss (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-085/197-CH", "Togekiss (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-086/197", "Espeon (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-092/197", "Lunatone (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-095/197", "Claydol (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-100/197", "Greavard (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-105/197", "Larvitar (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-106/197", "Pupitar (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-125/197-PP", "Charizard ex (Play! Pokémon Stamp Prize Pack Series 4-6)", "Variant"),
                new CartaSeed("VAR-125/197-J", "Charizard ex (Jumbo Obsidian Flames Stamp)", "Variant"),
                new CartaSeed("VAR-130/197-OBF", "Umbreon (Obsidian Flames Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-130/197-GS", "Umbreon (GameStop Stamp Reverse Holo)", "Variant"),
                new CartaSeed("VAR-130/197-CH", "Umbreon (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-131/197", "Houndour (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-133/197", "Houndoom (Non-Holo Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-136/197-CH", "Darkrai (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-136/197-PP", "Darkrai (Play! Pokémon Stamp Prize Pack Series Four)", "Variant"),
                new CartaSeed("VAR-139/197", "Salandit (Battle Academy 2024 Darkrai Deck Stamp)", "Variant"),
                new CartaSeed("VAR-140/197", "Salazzle (Battle Academy 2024 Darkrai Deck Stamp)", "Variant"),
                new CartaSeed("VAR-141/197-CH", "Scizor (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-141/197-GYM", "Scizor (Pokémon TCG Gym Stamp)", "Variant"),
                new CartaSeed("VAR-148/197", "Pawniard (Play! Pokémon Stamp Prize Pack Series Four)", "Variant"),
                new CartaSeed("VAR-149/197", "Bisharp (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-164/197-PP", "Pidgeot ex (Play! Pokémon Stamp Prize Pack Series 4-6)", "Variant"),
                new CartaSeed("VAR-164/197-PP6", "Pidgeot ex (Play! Pokémon Stamp Cosmos Holo Series Six)", "Variant"),
                new CartaSeed("VAR-164/197-GBL", "Pidgeot ex (Great Ball League Promo)", "Variant"),
                new CartaSeed("VAR-186/197-WCFT", "Arven (World Championships Deck 2024 Crushing Thorn)", "Variant"),
                new CartaSeed("VAR-186/197-WCDP", "Arven (World Championships Deck 2024 The 'Don)", "Variant"),
                new CartaSeed("VAR-188/197-REG", "Geeta (Regionals 2023 Reverse Holo)", "Variant"),
                new CartaSeed("VAR-188/197-STF", "Geeta (Regionals 2023 Staff Reverse Holo)", "Variant"),
                new CartaSeed("VAR-189/197-CH", "Letter of Encouragement (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-189/197-GYM", "Letter of Encouragement (Pokémon TCG Gym Stamp)", "Variant"),
                new CartaSeed("VAR-196/197-WCDP", "Town Store (World Championships Deck 2024 The 'Don)", "Variant"),
                new CartaSeed("VAR-196/197-GYM", "Town Store (Pokémon TCG Gym Stamp)", "Variant"),
                new CartaSeed("VAR-221/197", "Ryme (Professor Program)", "Variant")
        ), "OBSIDIAN_FLAMES", quantidadesPorColecao.get("Obsidian Flames"));

        inserirCartasColecao(agregado, perfectOrder, List.of(
                new CartaSeed("001", "Spinarak", "Common"),
                new CartaSeed("002", "Ariados", "Common"),
                new CartaSeed("003", "Shaymin", "Uncommon"),
                new CartaSeed("004", "Snivy", "Common"),
                new CartaSeed("005", "Servine", "Common"),
                new CartaSeed("006", "Serperior", "Rare"),
                new CartaSeed("007", "Scatterbug", "Common"),
                new CartaSeed("008", "Spewpa", "Common"),
                new CartaSeed("009", "Vivillon", "Uncommon"),
                new CartaSeed("010", "Rowlet", "Common"),
                new CartaSeed("011", "Dartrix", "Uncommon"),
                new CartaSeed("012", "Decidueye ex", "Double Rare"),
                new CartaSeed("013", "Fletchinder", "Common"),
                new CartaSeed("014", "Talonflame", "Uncommon"),
                new CartaSeed("015", "Salandit", "Common"),
                new CartaSeed("016", "Salazzle ex", "Double Rare"),
                new CartaSeed("017", "Turtonator", "Common"),
                new CartaSeed("018", "Seel", "Common"),
                new CartaSeed("019", "Dewgong", "Rare"),
                new CartaSeed("020", "Staryu", "Common"),
                new CartaSeed("021", "Mega Starmie ex", "Double Rare"),
                new CartaSeed("022", "Lapras ex", "Double Rare"),
                new CartaSeed("023", "Amaura", "Common"),
                new CartaSeed("024", "Aurorus", "Rare"),
                new CartaSeed("025", "Volcanion", "Uncommon"),
                new CartaSeed("026", "Shinx", "Common"),
                new CartaSeed("027", "Luxio", "Common"),
                new CartaSeed("028", "Luxray", "Rare"),
                new CartaSeed("029", "Dedenne", "Common"),
                new CartaSeed("030", "Clefairy", "Common"),
                new CartaSeed("031", "Mega Clefable ex", "Double Rare"),
                new CartaSeed("032", "Mawile", "Common"),
                new CartaSeed("033", "Espurr", "Common"),
                new CartaSeed("034", "Meowstic", "Uncommon"),
                new CartaSeed("035", "Spritzee", "Common"),
                new CartaSeed("036", "Aromatisse", "Uncommon"),
                new CartaSeed("037", "Nosepass", "Common"),
                new CartaSeed("038", "Probopass", "Uncommon"),
                new CartaSeed("039", "Hippopotas", "Common"),
                new CartaSeed("040", "Hippowdon", "Uncommon"),
                new CartaSeed("041", "Landorus", "Rare"),
                new CartaSeed("042", "Binacle", "Common"),
                new CartaSeed("043", "Barbaracle", "Uncommon"),
                new CartaSeed("044", "Tyrunt", "Common"),
                new CartaSeed("045", "Tyrantrum", "Rare"),
                new CartaSeed("046", "Hawlucha", "Common"),
                new CartaSeed("047", "Mega Zygarde ex", "Double Rare"),
                new CartaSeed("048", "Gastly", "Common"),
                new CartaSeed("049", "Haunter", "Common"),
                new CartaSeed("050", "Gengar", "Rare"),
                new CartaSeed("051", "Skorupi", "Common"),
                new CartaSeed("052", "Drapion", "Uncommon"),
                new CartaSeed("053", "Yveltal ex", "Double Rare"),
                new CartaSeed("054", "Chien-Pao", "Rare"),
                new CartaSeed("055", "Mega Skarmory ex", "Double Rare"),
                new CartaSeed("056", "Honedge", "Common"),
                new CartaSeed("057", "Doublade", "Common"),
                new CartaSeed("058", "Aegislash", "Uncommon"),
                new CartaSeed("059", "Klefki", "Common"),
                new CartaSeed("060", "Rattata", "Common"),
                new CartaSeed("061", "Raticate", "Uncommon"),
                new CartaSeed("062", "Meowth ex", "Double Rare"),
                new CartaSeed("063", "Snorlax", "Common"),
                new CartaSeed("064", "Bunnelby", "Common"),
                new CartaSeed("065", "Diggersby", "Uncommon"),
                new CartaSeed("066", "Fletchling", "Common"),
                new CartaSeed("067", "Furfrou", "Common"),
                new CartaSeed("068", "Antique Jaw Fossil", "Common"),
                new CartaSeed("069", "Antique Sail Fossil", "Common"),
                new CartaSeed("070", "Core Memory", "Uncommon"),
                new CartaSeed("071", "Crushing Hammer", "Uncommon"),
                new CartaSeed("072", "Energy Search", "Common"),
                new CartaSeed("073", "Energy Swatter", "Uncommon"),
                new CartaSeed("074", "Hole-Digging Shovel", "Uncommon"),
                new CartaSeed("075", "Jacinthe", "Uncommon"),
                new CartaSeed("076", "Judge", "Uncommon"),
                new CartaSeed("077", "Lumiose City", "Uncommon"),
                new CartaSeed("078", "Lumiose Galette", "Common"),
                new CartaSeed("079", "Naveen", "Uncommon"),
                new CartaSeed("080", "Poké Ball", "Common"),
                new CartaSeed("081", "Poké Pad", "Common"),
                new CartaSeed("082", "Pokémon Catcher", "Uncommon"),
                new CartaSeed("083", "Potion", "Common"),
                new CartaSeed("084", "Rosa's Encouragement", "Uncommon"),
                new CartaSeed("085", "Tarragon", "Uncommon"),
                new CartaSeed("086", "Growing Grass Energy", "Rare"),
                new CartaSeed("087", "Rocky Fighting Energy", "Rare"),
                new CartaSeed("088", "Telepathic Psychic Energy", "Rare"),
                new CartaSeed("089", "Spewpa", "Illustration Rare"),
                new CartaSeed("090", "Rowlet", "Illustration Rare"),
                new CartaSeed("091", "Talonflame", "Illustration Rare"),
                new CartaSeed("092", "Aurorus", "Illustration Rare"),
                new CartaSeed("093", "Dedenne", "Illustration Rare"),
                new CartaSeed("094", "Clefairy", "Illustration Rare"),
                new CartaSeed("095", "Espurr", "Illustration Rare"),
                new CartaSeed("096", "Probopass", "Illustration Rare"),
                new CartaSeed("097", "Drapion", "Illustration Rare"),
                new CartaSeed("098", "Doublade", "Illustration Rare"),
                new CartaSeed("099", "Raticate", "Illustration Rare"),
                new CartaSeed("100", "Decidueye ex", "Ultra Rare"),
                new CartaSeed("101", "Salazzle ex", "Ultra Rare"),
                new CartaSeed("102", "Mega Starmie ex", "Ultra Rare"),
                new CartaSeed("103", "Mega Clefable ex", "Ultra Rare"),
                new CartaSeed("104", "Mega Zygarde ex", "Ultra Rare"),
                new CartaSeed("105", "Yveltal ex", "Ultra Rare"),
                new CartaSeed("106", "Mega Skarmory ex", "Ultra Rare"),
                new CartaSeed("107", "Meowth ex", "Ultra Rare"),
                new CartaSeed("108", "Energy Recycler", "Ultra Rare"),
                new CartaSeed("109", "Forest of Vitality", "Ultra Rare"),
                new CartaSeed("110", "Jacinthe", "Ultra Rare"),
                new CartaSeed("111", "Lumiose City", "Ultra Rare"),
                new CartaSeed("112", "Naveen", "Ultra Rare"),
                new CartaSeed("113", "Poké Pad", "Ultra Rare"),
                new CartaSeed("114", "Rosa's Encouragement", "Ultra Rare"),
                new CartaSeed("115", "Sacred Ash", "Ultra Rare"),
                new CartaSeed("116", "Tarragon", "Ultra Rare"),
                new CartaSeed("117", "Wondrous Patch", "Ultra Rare"),
                new CartaSeed("118", "Mega Starmie ex", "Special Illustration Rare"),
                new CartaSeed("119", "Mega Clefable ex", "Special Illustration Rare"),
                new CartaSeed("120", "Mega Zygarde ex", "Special Illustration Rare"),
                new CartaSeed("121", "Meowth ex", "Special Illustration Rare"),
                new CartaSeed("122", "Jacinthe", "Special Illustration Rare"),
                new CartaSeed("123", "Rosa's Encouragement", "Special Illustration Rare"),
                new CartaSeed("124", "Mega Zygarde ex", "Mega Hyper Rare"),
                new CartaSeed("MEP 64", "Serperior (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 64-S", "Serperior (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 65", "Barbaracle (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 65-S", "Barbaracle (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 66", "Tyrantrum (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 66-S", "Tyrantrum (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 67", "Doublade (Build & Battle Deck Promo)", "Promo"),
                new CartaSeed("MEP 67-S", "Doublade (Staff Stamped Promo)", "Promo"),
                new CartaSeed("MEP 68", "Makuhita (Single Blister Pack)", "Promo"),
                new CartaSeed("MEP 69", "Chikorita (3-Blister Pack)", "Promo"),
                new CartaSeed("MEP 70", "Tyrunt (Elite Trainer Box Promo)", "Promo"),
                new CartaSeed("MEP 70-PC", "Tyrunt (Pokémon Center ETB Promo)", "Promo"),
                new CartaSeed("MEP 71", "Mega Zygarde ex (Mega Zygarde ex Premium Collection Box)", "Promo"),
                new CartaSeed("MEP 072", "Mega Clefable ex (Mega Moonlit Tins)", "Promo"),
                new CartaSeed("VAR-006/088", "Serperior (Asia Promo Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-012/088", "Decidueye ex (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-019/088", "Dewgong (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-021/088", "Mega Starmie ex (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-024/088-POR", "Aurorus (Perfect Order Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-024/088-PP", "Aurorus (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-024/088-ASIA", "Aurorus (Asia Promo Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-028/088-POR", "Luxray (Perfect Order Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-028/088-ASIA", "Luxray (Asia Promo Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-028/088-PP", "Luxray (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-041/088", "Landorus (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-045/088-PP", "Tyrantrum (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-045/088-PROF", "Tyrantrum (Professor Program Stamp)", "Variant"),
                new CartaSeed("VAR-047/088", "Mega Zygarde ex (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-048/088", "Gastly (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-049/088", "Haunter (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-050/088-NH", "Gengar (Non-Holo Perfect Order Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-050/088-EB", "Gengar (EB Games Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-050/088-GS", "Gengar (GameStop Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-050/088-PP", "Gengar (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-050/088-PPCH", "Gengar (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-050/088-PP2", "Gengar (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-053/088", "Yveltal ex (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-055/088", "Mega Skarmory ex (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-062/088-UBL", "Meowth ex (Ultra Ball League)", "Variant"),
                new CartaSeed("VAR-062/088-CH", "Meowth ex (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-070/088", "Core Memory (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-076/088-REG", "Judge (Regional Championships)", "Variant"),
                new CartaSeed("VAR-076/088-STF", "Judge (Regional Championships Staff)", "Variant"),
                new CartaSeed("VAR-076/088-CH", "Judge (Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-081/088-PPCH", "Poké Pad (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-081/088-ASIA", "Poké Pad (Asia Promo Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-081/088-LAIC", "Poké Pad (Latin America Internationals 2027 Reverse Holo)", "Variant"),
                new CartaSeed("VAR-084/088-NH", "Rosa's Encouragement (Non-Holo Perfect Order Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-084/088-NH2", "Rosa's Encouragement (Non-Holo Perfect Order Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-084/088-T8", "Rosa's Encouragement (Professor Program Top 8)", "Variant"),
                new CartaSeed("VAR-084/088-T4", "Rosa's Encouragement (Professor Program Top 4)", "Variant"),
                new CartaSeed("VAR-084/088-FIN", "Rosa's Encouragement (Professor Program Finalist)", "Variant"),
                new CartaSeed("VAR-084/088-CHM", "Rosa's Encouragement (Professor Program Champion)", "Variant"),
                new CartaSeed("VAR-084/088-30TH", "Rosa's Encouragement (30th Celebration Stamp Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-084/088-PP", "Rosa's Encouragement (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-086/088-NH", "Growing Grass Energy (Non-Holo Perfect Order Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-086/088-PPCH", "Growing Grass Energy (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-086/088-PP", "Growing Grass Energy (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-087/088-NH", "Rocky Fighting Energy (Non-Holo Perfect Order Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-087/088-PPCH", "Rocky Fighting Energy (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-087/088-PP", "Rocky Fighting Energy (Play! Pokémon)", "Variant"),
                new CartaSeed("VAR-088/088-NH", "Telepathic Psychic Energy (Non-Holo Pitch Black Build & Battle Box)", "Variant"),
                new CartaSeed("VAR-088/088-PPCH", "Telepathic Psychic Energy (Play! Pokémon Cosmos Holo)", "Variant"),
                new CartaSeed("VAR-088/088-PP", "Telepathic Psychic Energy (Play! Pokémon)", "Variant")
        ), "PERFECT_ORDER", quantidadesPorColecao.get("Perfect Order"));

        log.info("Seed de coleções Pokémon concluído com sucesso.");
    }

    private ColecaoPokemon criarOuObterColecao(Agregado agregado, String nome, String codigo, int ano, int totalCartas) {
        return colecaoPokemonRepository.findByAgregadoIdOrderByAnoDescNomeAsc(agregado.getId()).stream()
                .filter(c -> nome.equalsIgnoreCase(c.getNome()))
                .findFirst()
                .orElseGet(() -> {
                    ColecaoPokemon col = new ColecaoPokemon();
                    col.setAgregadoId(agregado.getId());
                    col.setNome(nome);
                    col.setCodigo(codigo);
                    col.setAno(ano);
                    col.setTotalCartas(totalCartas);
                    return colecaoPokemonRepository.save(col);
                });
    }

    private void inserirCartasCompletas(Agregado agregado,
                                        ColecaoPokemon colecao,
                                        List<CartaCompletaSeed> cartas) {
        for (CartaCompletaSeed s : cartas) {
            CartaPokemon carta = new CartaPokemon();
            carta.setAgregadoId(agregado.getId());
            carta.setColecao(colecao);
            carta.setNumeroCarta(s.numeroCarta());
            carta.setNome(s.nome());
            carta.setRaridade(s.raridade());
            carta.setIdioma(s.idioma() != null ? s.idioma() : "EN");
            carta.setEstado(s.estado() != null ? s.estado() : "NM");
            carta.setVariante(s.variante() != null ? s.variante() : "STANDARD");
            carta.setQuantidade(Math.max(0, s.quantidade()));
            carta.setPrecoMedio(s.precoMedio() != null ? s.precoMedio() : BigDecimal.ZERO);
            carta.setImagemUrl(s.imagemUrl());
            carta.setNotas(s.notas());
            cartaPokemonRepository.save(carta);
        }
    }

    private void inserirCartasColecao(Agregado agregado,
                                      ColecaoPokemon colecao,
                                      List<CartaSeed> cartas,
                                      String regraSet,
                                      List<QtdInicial> quantidades) {
        for (CartaSeed s : cartas) {
            int qtdStandard = resolverQuantidade(quantidades, s.numeroCarta(), "STANDARD");
            inserirCarta(agregado, colecao, s.numeroCarta(), s.nome(), s.raridade(), "STANDARD", qtdStandard);

            boolean criarParallel = elegivelParallel(regraSet, s.numeroCarta())
                    || resolverQuantidade(quantidades, s.numeroCarta(), "PARALLEL") > 0;
            if (criarParallel) {
                int qtdParallel = resolverQuantidade(quantidades, s.numeroCarta(), "PARALLEL");
                inserirCarta(agregado, colecao, s.numeroCarta(), s.nome(), s.raridade(), "PARALLEL", qtdParallel);
            }
        }
    }

    private int resolverQuantidade(List<QtdInicial> quantidades, String numeroCarta, String variante) {
        if (quantidades == null || quantidades.isEmpty() || numeroCarta == null || !numeroCarta.matches("\\d+")) {
            return 0;
        }
        int num = Integer.parseInt(numeroCarta);
        return quantidades.stream()
                .filter(q -> q.numInt() == num && variante.equals(q.variante()))
                .mapToInt(QtdInicial::quantidade)
                .sum();
    }

    private void inserirCarta(Agregado agregado,
                              ColecaoPokemon colecao,
                              String numeroCarta,
                              String nome,
                              String raridade,
                              String variante,
                              int quantidade) {
        CartaPokemon carta = new CartaPokemon();
        carta.setAgregadoId(agregado.getId());
        carta.setColecao(colecao);
        carta.setNumeroCarta(numeroCarta);
        carta.setNome(nome);
        carta.setRaridade(raridade);
        carta.setIdioma("EN");
        carta.setEstado("NM");
        carta.setVariante(variante);
        carta.setQuantidade(Math.max(0, quantidade));
        carta.setPrecoMedio(BigDecimal.ZERO);
        cartaPokemonRepository.save(carta);
    }

    private boolean elegivelParallel(String regraSet, String numeroCarta) {
        if (numeroCarta == null || !numeroCarta.matches("\\d+")) {
            return false;
        }
        int num = Integer.parseInt(numeroCarta);
        if ("DELTA_REIGN".equals(regraSet)) {
            return num < 104 && !DELTA_EXCLUIDOS_PARALLEL.contains(num);
        }
        if ("PITCH_BLACK".equals(regraSet)) {
            return num < 85 && !PITCH_BLACK_EXCLUIDOS_PARALLEL.contains(num);
        }
        return false;
    }
}
