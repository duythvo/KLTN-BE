package fit.iuh.innovation.service.form;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rows of the removed v1 template engine (configured fields, filled values, positional fields) may still exist in a
 * database created before its removal. They have no entity any more; deleting a template or a round removes the
 * rows pointing at it so their foreign keys never block the delete. A database without those tables is left alone.
 */
@Component
@RequiredArgsConstructor
public class LegacyTemplateRows {
    private final JdbcTemplate jdbc;
    private final Map<String, Boolean> tables = new ConcurrentHashMap<>();

    public void deleteFor(String templateId, List<String> versionIds) {
        if (exists("form_data")) jdbc.update("DELETE FROM form_data WHERE form_template_id = ?", templateId);
        if (exists("form_field")) jdbc.update("DELETE FROM form_field WHERE form_template_id = ?", templateId);
        if (exists("template_field") && !versionIds.isEmpty()) {
            String marks = String.join(",", Collections.nCopies(versionIds.size(), "?"));
            jdbc.update("DELETE FROM template_field WHERE template_version_id IN (" + marks + ")", versionIds.toArray());
        }
    }

    private boolean exists(String table) {
        return tables.computeIfAbsent(table, t -> {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = ?",
                    Integer.class, t.toLowerCase(Locale.ROOT));
            return count != null && count > 0;
        });
    }
}
