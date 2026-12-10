package fit.iuh.shared.service.admin;

import fit.iuh.shared.configuration.BackupProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component @RequiredArgsConstructor
public class PostgresBackupWriter {
    private final BackupProperties config;
    private final Environment environment;

    /** Tham số pg_dump: chỉ phân hệ Sáng kiến — bảng của Đánh giá giữ cấu trúc, bỏ dữ liệu ({@link BackupScope}). */
    public static List<String> dumpArguments() {
        var args = new java.util.ArrayList<>(List.of("--format=custom", "--no-owner", "--no-acl", "--no-password"));
        BackupScope.EVALUATION_TABLES.stream().sorted().forEach(t -> args.add("--exclude-table-data=" + t));
        return args;
    }

    public void write(Path destination) throws Exception {
        String jdbc = environment.getRequiredProperty("spring.datasource.url");
        if (!jdbc.startsWith("jdbc:postgresql://")) throw new IllegalStateException("PostgreSQL URL required");
        URI uri = URI.create(jdbc.substring(5));
        var command = new java.util.ArrayList<>(config.getCommandPrefix());
        command.add(config.getPgDump());
        command.addAll(dumpArguments());
        var builder = new ProcessBuilder(command);
        var env = builder.environment();
        env.put("PGHOST", uri.getHost());
        env.put("PGPORT", String.valueOf(uri.getPort() < 0 ? 5432 : uri.getPort()));
        env.put("PGDATABASE", URLDecoder.decode(uri.getPath().substring(1), StandardCharsets.UTF_8));
        env.put("PGUSER", environment.getRequiredProperty("spring.datasource.username"));
        env.put("PGPASSWORD", environment.getRequiredProperty("spring.datasource.password"));
        env.put("PGCONNECT_TIMEOUT", "15");
        if (uri.getQuery() != null) {
            for (String part : uri.getQuery().split("&")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2 && pair[0].equals("sslmode")) env.put("PGSSLMODE", pair[1]);
            }
        }
        Path errors = Files.createTempFile(destination.getParent(), "pg-dump-", ".log");
        Process process = null;
        try {
            process = builder.redirectError(errors.toFile()).redirectOutput(destination.toFile()).start();
            if (!process.waitFor(config.getTimeoutSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("pg_dump timed out");
            }
            if (process.exitValue() != 0 || !Files.isRegularFile(destination) || Files.size(destination) < 5) {
                throw new IllegalStateException("pg_dump failed, exit=" + process.exitValue());
            }
            try (var input = Files.newInputStream(destination)) {
                if (!new String(input.readNBytes(5), StandardCharsets.US_ASCII).equals("PGDMP")) {
                    throw new IllegalStateException("Invalid PostgreSQL archive");
                }
            }
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            Files.deleteIfExists(errors);
        }
    }
}
