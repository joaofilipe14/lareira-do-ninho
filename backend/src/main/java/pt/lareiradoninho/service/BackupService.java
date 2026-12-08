package pt.lareiradoninho.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class BackupService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final ZoneId LISBOA = ZoneId.of("Europe/Lisbon");

    @Value("${lareira.backup.enabled:true}")
    private boolean enabled;

    @Value("${lareira.backup.directory:backups/lareira-do-ninho}")
    private String directory;

    @Value("${lareira.backup.pg-dump-command:pg_dump}")
    private String pgDumpCommand;

    @Value("${lareira.backup.host:localhost}")
    private String host;

    @Value("${lareira.backup.port:5432}")
    private String port;

    @Value("${lareira.backup.database:lareira_do_ninho}")
    private String database;

    @Value("${lareira.backup.username:postgres}")
    private String username;

    @Value("${lareira.backup.password:}")
    private String password;

    @Value("${lareira.backup.keep-last:30}")
    private int keepLast;

    @Value("${lareira.backup.fail-import-on-error:false}")
    private boolean failImportOnError;

    public Path executarBackupAntesImportacao(String contexto) {
        if (!enabled) {
            return null;
        }
        try {
            Path dirPath = Paths.get(directory);
            Files.createDirectories(dirPath);

            String timestamp = LocalDateTime.now(LISBOA).format(TS_FMT);
            Path ficheiroBackup = dirPath.resolve("backup_" + timestamp + ".sql");

            ProcessBuilder pb = new ProcessBuilder(
                    pgDumpCommand,
                    "-h", host,
                    "-p", port,
                    "-U", username,
                    "-F", "p",
                    "-f", ficheiroBackup.toAbsolutePath().toString(),
                    database
            );

            if (password != null && !password.isBlank()) {
                pb.environment().put("PGPASSWORD", password);
            }
            pb.redirectErrorStream(true);

            Process process = pb.start();
            StringBuilder saida = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String linha;
                while ((linha = reader.readLine()) != null) {
                    saida.append(linha).append('\n');
                }
            }

            boolean terminou = process.waitFor(60, TimeUnit.SECONDS);
            if (!terminou) {
                process.destroyForcibly();
                throw new IllegalStateException("pg_dump excedeu o tempo limite (60s)");
            }

            if (process.exitValue() != 0) {
                throw new IllegalStateException("pg_dump terminou com código " + process.exitValue() + ": " + saida);
            }

            limparBackupsAntigos(dirPath);
            log.info("Backup criado ({}) em {}", contexto, ficheiroBackup.toAbsolutePath());
            return ficheiroBackup;

        } catch (Exception e) {
            log.error("Falha ao criar backup antes da importação ({}): {}", contexto, e.getMessage());
            if (failImportOnError) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Não foi possível criar backup da base de dados antes de importar: " + e.getMessage()
                );
            }
            return null;
        }
    }

    private void limparBackupsAntigos(Path dirPath) {
        if (keepLast <= 0) return;
        try (var stream = Files.list(dirPath)) {
            List<Path> ficheiros = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith("backup_"))
                    .sorted(Comparator.comparing(Path::getFileName).reversed())
                    .toList();

            if (ficheiros.size() > keepLast) {
                for (Path antigo : ficheiros.subList(keepLast, ficheiros.size())) {
                    Files.deleteIfExists(antigo);
                }
            }
        } catch (Exception e) {
            log.warn("Não foi possível limpar backups antigos: {}", e.getMessage());
        }
    }
}