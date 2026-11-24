package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.template.EesDataCatalog;
import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class EesDataCatalogTest {
    final EesDataCatalog catalog = new EesDataCatalog();

    @Test void everyVariableAFunctionSendsHasALabelledCatalogEntry() {
        for (var t : EvaluationFormTemplateController.TEMPLATES) {
            Set<String> columns = new HashSet<>();
            t.variables().forEach(v -> catalog.entry(v).filter(EesDataCatalog.Entry::list)
                    .ifPresent(e -> e.columns().forEach(c -> columns.add(c.key()))));
            for (var v : t.variables()) {
                if (columns.contains(v) && catalog.entry(v).map(e -> e.slots() == null || !e.slots().contains(t.code())).orElse(true)) continue;
                var entry = catalog.entry(v).orElseThrow(() -> new AssertionError(t.code() + ": thiếu " + v));
                assertTrue(entry.slots() != null && entry.slots().contains(t.code()), t.code() + " không có trong slots của " + v);
                assertFalse(entry.label().isBlank());
            }
        }
        assertEquals(EvaluationFormTemplateController.TEMPLATES.size(), catalog.catalog().slots().size());
        catalog.catalog().entries().forEach(e -> assertTrue(catalog.catalog().groups().stream().anyMatch(g -> g.id().equals(e.group())), e.key()));
    }

    static MarkerFieldSchema field(String type, String key, Map<String, String> params, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema("f", "F", type, null, null, null, columns, null, null, null, 1.0, null, null, null, null, null,
                new FieldSource("system", key, null, null, null, null, null, null, null, params));
    }

    @Test void configurationIsCheckedAgainstTheCatalog() {
        var params = Map.of("title", "TITLE_LDTT_CN", "stage", "DECISION", "scope", "UNIT");
        var name = new MarkerFieldSchema("c", "Họ tên", "text", null, null, null, null, null, null, null, 1.0, null, null, null, null, null,
                new FieldSource("system", "fullName", null, null, null, null, null, null, null));
        var list = field("table", "awardList", params, List.of(name));
        assertDoesNotThrow(() -> catalog.validate(list));
        assertDoesNotThrow(() -> catalog.validate(field("text", "awardCount", params, null)));
        for (var bad : List.of(
                field("text", "nope", null, null),                                            // không có trong danh mục
                field("text", "awardList", params, null),                                     // danh sách đặt vào ô chữ
                field("table", "academicYear", null, List.of(name)),                          // một giá trị đặt vào bảng
                field("text", "awardCount", Map.of("title", "TITLE_CSTDCS", "stage", "X", "scope", "UNIT"), null), // mốc lạ
                field("text", "awardCount", Map.of("title", "TITLE_CSTDCS", "scope", "UNIT"), null),              // thiếu mốc
                field("text", "userSignature", null, null),                                   // chữ ký đặt vào ô chữ
                field("table", "awardList", params, List.of(field("text", "academicYear", null, null)))))      // cột không thuộc danh sách
            assertThrows(MarkerTemplateValidationException.class, () -> catalog.validate(bad), bad.toString());
    }
}
