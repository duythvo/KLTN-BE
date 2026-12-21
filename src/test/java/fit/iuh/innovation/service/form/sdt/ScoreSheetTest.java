package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.ComputedFields;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * Bảng chấm điểm: ô điểm của từng dòng tiêu chí, giới hạn theo mức tối đa, nhóm cộng / chọn 1 mức,
 * tổng tự tính.
 */
class ScoreSheetTest {
    static MarkerFieldSchema score(String name, double max) {
        return new MarkerFieldSchema(
                name, name, "number", null, null, null, null, null, null, null, 1.0, null, null,
                null, null, null, null, 0.0, max, "score", null, null, null);
    }

    static MarkerFieldSchema computed(String name, String op, String... of) {
        return new MarkerFieldSchema(
                name,
                name,
                "number",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                1.0,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new MarkerFieldSchema.Compute(op, List.of(of)),
                null);
    }

    /** Mức của nhóm "chọn 1": điểm cố định (min = max). */
    static MarkerFieldSchema level(String name, double points) {
        return new MarkerFieldSchema(
                name, name, "number", null, null, null, null, null, null, null, 1.0, null, null,
                null, null, null, null, points, points, null, null, null, null);
    }

    // Mẫu 07 thu gọn: I = I.1 + I.2; II.1 chọn 1 mức (60 / 50); II = II.1 + II.2; tổng = I + II
    final List<MarkerFieldSchema> sheet =
            List.of(
                    score("i1", 20),
                    score("i2", 20),
                    computed("i", "sum", "i1", "i2"),
                    level("ii1_1", 60),
                    level("ii1_2", 50),
                    computed("ii1", "pick", "ii1_1", "ii1_2"),
                    score("ii2", 30),
                    computed("ii", "sum", "ii1", "ii2"),
                    computed("tong", "sum", "i", "ii"));

    @Test
    void totalsAreComputedByTheServerAndIgnoreWhatTheClientSent() {
        var r =
                ComputedFields.apply(
                        sheet,
                        Map.of("i1", "18", "i2", 20, "ii1_2", "50", "ii2", "25.5", "tong", "999"));
        assertEquals(List.of(), r.issues());
        assertEquals("38", r.values().get("i"));
        assertEquals("50", r.values().get("ii1"));
        assertEquals("75.5", r.values().get("ii"));
        assertEquals("113.5", r.values().get("tong"));
        assertFalse(
                ComputedFields.apply(sheet, Map.of()).values().containsKey("tong"),
                "chưa chấm: ô tổng để trống");
    }

    @Test
    void onlyOneLevelOfAPickGroupAndEachScoreWithinItsMaximum() {
        assertEquals(
                List.of("ii1: ii1 — chỉ chọn một mức"),
                ComputedFields.apply(sheet, Map.of("ii1_1", "60", "ii1_2", "50")).issues());
        var values = new MarkerValueValidator();
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> values.validate(sheet, Map.of("i1", "21"), false));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> values.validate(sheet, Map.of("ii1_1", "55"), false),
                "một mức chỉ nhận đúng điểm của mức");
        assertDoesNotThrow(() -> values.validate(sheet, Map.of("i1", "20", "ii1_1", "60"), false));
    }

    @Test
    void configurationRejectsCyclesAndNonNumberSources() {
        var validator = new MarkerTemplateValidator();
        assertEquals(sheet.size(), validator.normalize(sheet).size());
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        validator.normalize(
                                List.of(computed("a", "sum", "b"), computed("b", "sum", "a"))));
        var text =
                new MarkerFieldSchema(
                        "t", "t", "text", null, null, null, null, null, null, null, 1.0);
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.normalize(List.of(text, computed("s", "sum", "t"))));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.normalize(List.of(computed("s", "avg", "x"))));
    }

    @Test
    void chosenCellsOfAFixedTableBecomeVariablesAndOtherCellsStay() throws Exception {
        String row =
                "<w:tr><w:tc><w:p><w:r><w:t>%s</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>%s</w:t></w:r></w:p></w:tc><w:tc><w:p/></w:tc></w:tr>";
        byte[] source =
                SdtEngineTest.docx(
                        "<w:tbl><w:tblPr>"
                                + SdtEngineTest.BORDERS
                                + "</w:tblPr><w:tblGrid><w:gridCol/><w:gridCol/><w:gridCol/></w:tblGrid>"
                                + String.format(row, "Tiêu chí", "Tối đa")
                                + String.format(row, "Đoàn kết", "20")
                                + String.format(row, "Kỷ luật", "20")
                                + "</w:tbl>");
        var transformer = new TableFieldTransformer(new TableClassifier());
        int scoreColumn = 2; // gridStart of the 3rd column
        byte[] out =
                transformer
                        .applyCells(
                                source,
                                0,
                                List.of(
                                        new TableFieldTransformer.CellSpec(
                                                1, scoreColumn, "i1", "Đoàn kết"),
                                        new TableFieldTransformer.CellSpec(
                                                2, scoreColumn, "i2", "Kỷ luật")))
                        .docx();
        var controls = new SdtInspector().inspect(out);
        assertEquals(
                Set.of("i1", "i2"), new HashSet<>(controls.stream().map(c -> c.key()).toList()));
        var fill =
                new SdtFillServiceImpl(
                        new SdtTemplateValidator(new MarkerTemplateValidator(), new SdtInspector()),
                        new MarkerValueValidator(),
                        new SdtInspector());
        String text =
                DocxXml.open(
                                fill.fill(
                                        out,
                                        List.of(score("i1", 20), score("i2", 20)),
                                        Map.of("i1", "18", "i2", "19"),
                                        true,
                                        true))
                        .doc(DOCUMENT)
                        .getDocumentElement()
                        .getTextContent();
        assertTrue(
                text.contains("Đoàn kết")
                        && text.contains("Tối đa")
                        && text.contains("18")
                        && text.contains("19"),
                text);
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        transformer.applyCells(
                                out,
                                0,
                                List.of(
                                        new TableFieldTransformer.CellSpec(
                                                1, scoreColumn, "x", "x"))),
                "ô đã có biến");
    }
}
