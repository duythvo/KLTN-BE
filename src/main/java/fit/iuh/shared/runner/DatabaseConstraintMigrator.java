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
        try {
            log.info("Updating template_field and form_field constraints to include IMAGE...");
            jdbcTemplate.execute("ALTER TABLE template_field DROP CONSTRAINT IF EXISTS template_field_data_type_check");
            jdbcTemplate.execute("ALTER TABLE template_field ADD CONSTRAINT template_field_data_type_check CHECK (data_type IN ('TEXT', 'NUMBER', 'DATE', 'TABLE', 'IMAGE'))");
            
            jdbcTemplate.execute("ALTER TABLE form_field DROP CONSTRAINT IF EXISTS form_field_field_type_check");
            jdbcTemplate.execute("ALTER TABLE form_field ADD CONSTRAINT form_field_field_type_check CHECK (field_type IN ('TEXT', 'LONG_TEXT', 'TEXTAREA', 'NUMBER', 'DATE', 'CHECKBOX', 'RADIO', 'DROPDOWN', 'SELECT', 'FILE', 'TABLE', 'RICH_TEXT', 'IMAGE'))");
            
            log.info("Successfully updated template_field_data_type_check and form_field_field_type_check constraints.");
        } catch (Exception e) {
            log.warn("Could not alter constraints: {}", e.getMessage());
        }
    }
}
