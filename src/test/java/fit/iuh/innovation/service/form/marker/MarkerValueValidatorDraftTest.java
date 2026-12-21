package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** SK-09: "Lưu nháp" Mẫu 1 khi còn ô bắt buộc trống — bản nháp lưu được, nộp (đủ ô) vẫn bị chặn. */
class MarkerValueValidatorDraftTest {
    static MarkerFieldSchema field(
            String name, String type, Boolean required, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema(
                name, name, type, required, null, null, columns, null, null, null, 1.0, null, null,
                null, null, null, null);
    }

    final List<MarkerFieldSchema> fields =
            List.of(
                    field("ten_sang_kien", "text", true, null),
                    field(
                            "bang_2",
                            "table",
                            false,
                            List.of(field("ngay_sinh", "text", true, null))),
                    field("ngay_ky", "date", false, null));
    final MarkerValueValidator validator = new MarkerValueValidator();

    @Test
    void draftAllowsEmptyRequiredCells() {
        Map<String, Object> values = Map.of("bang_2", List.of(Map.of()));
        assertDoesNotThrow(() -> validator.validate(fields, values, false, false));
        var error =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () -> validator.validate(fields, values, false));
        assertTrue(
                error.getIssues().contains("ten_sang_kien: bắt buộc nhập"),
                error.getIssues().toString());
        assertTrue(
                error.getIssues().contains("bang_2.0.ngay_sinh: bắt buộc nhập"),
                error.getIssues().toString());
    }

    @Test
    void draftStillRejectsMalformedValues() {
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.validate(fields, Map.of("ngay_ky", "31/02/2026"), false, false));
    }
}
