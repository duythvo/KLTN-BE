package fit.iuh.shared.runner;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(0)
@RequiredArgsConstructor
@Slf4j
public class DatabaseConstraintMigrator implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        applySchemaExtras();
    }

    /**
     * Constraints, ON DELETE foreign keys and indexes that Hibernate does not create are applied
     * here, idempotently, so a database where Flyway is off (FLYWAY_ENABLED=false, demo profile)
     * matches the migrated ones.
     */
    private void applySchemaExtras() {
        try {
            String database =
                    jdbcTemplate.execute(
                            (java.sql.Connection c) -> c.getMetaData().getDatabaseProductName());
            if (!"PostgreSQL".equals(database)) return; // H2 test databases
            String script =
                    new org.springframework.core.io.ClassPathResource("db/extras/schema-extras.sql")
                            .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            jdbcTemplate.execute(script);
            log.info("Schema extras applied (db/extras/schema-extras.sql)");
        } catch (Exception e) {
            log.error("Could not apply db/extras/schema-extras.sql: {}", e.getMessage(), e);
        }
    }
}
