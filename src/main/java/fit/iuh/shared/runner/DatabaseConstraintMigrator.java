package fit.iuh.shared.runner;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Chạy lúc khởi động: áp các ràng buộc, khóa ngoại và index mà Hibernate không tạo (xem {@link
 * #applySchemaExtras()}).
 */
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
     * Các ràng buộc, khóa ngoại ON DELETE và index mà Hibernate không tạo được áp ở đây
     * (idempotent), để database tắt Flyway (FLYWAY_ENABLED=false, profile demo) giống database đã
     * chạy migration.
     */
    private void applySchemaExtras() {
        try {
            String database =
                    jdbcTemplate.execute(
                            (java.sql.Connection c) -> c.getMetaData().getDatabaseProductName());
            if (!"PostgreSQL".equals(database)) return; // database H2 khi test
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
