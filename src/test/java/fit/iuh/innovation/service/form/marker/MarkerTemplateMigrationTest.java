package fit.iuh.innovation.service.form.marker;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

class MarkerTemplateMigrationTest {
    @Test void additiveMigrationIsRepeatableAndPreservesLegacyRows() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:marker_migration;MODE=PostgreSQL", "sa", "")) {
            try (var statement = connection.createStatement()) {
                statement.execute("create table template_version (template_version_id varchar(255) primary key, file_key varchar(255))");
                statement.execute("create table generated_documents (id varchar(255) primary key)");
                statement.execute("insert into template_version values ('legacy', 'original-v1.docx')");
            }
            var migration = new ClassPathResource("sql/migration_template_marker_v2.sql");
            ScriptUtils.executeSqlScript(connection, migration);
            ScriptUtils.executeSqlScript(connection, migration);
            try (var statement = connection.createStatement(); var result = statement.executeQuery("select file_key, engine_version, fields_v2_json, original_file_path from template_version where template_version_id = 'legacy'")) {
                assertTrue(result.next());
                assertEquals("original-v1.docx", result.getString("file_key"));
                assertNull(result.getString("engine_version"));
                assertNull(result.getString("fields_v2_json"));
                assertNull(result.getString("original_file_path"));
                assertFalse(result.next());
            }
        }
    }
}
