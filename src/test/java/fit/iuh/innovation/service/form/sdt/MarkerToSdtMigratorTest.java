package fit.iuh.innovation.service.form.sdt;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.DocxMarkerInspector;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** "Nâng cấp lên v3" on the real v2 contract fixtures: every marker becomes a content control that fills like v2. */
class MarkerToSdtMigratorTest {
    static final ObjectMapper JSON = new ObjectMapper();
    final MarkerTemplateValidator v2 = new MarkerTemplateValidator();
    final SdtInspector inspector = new SdtInspector();
    final SdtTemplateValidator v3 = new SdtTemplateValidator(new MarkerTemplateValidator(), inspector);
    final SdtFillService fill = new SdtFillService(v3, new MarkerValueValidator(), inspector);
    final MarkerToSdtMigrator migrator = new MarkerToSdtMigrator();

    static byte[] fixture(String name, String file) throws Exception {
        try (var in = MarkerToSdtMigratorTest.class.getResourceAsStream("/docx-marker/" + name + "/" + file)) {
            assertNotNull(in, name + "/" + file);
            return in.readAllBytes();
        }
    }

    static String documentXml(byte[] docx) {
        return new String(FloatingFieldTransformerTest.raw(docx), StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"split-runs", "leaders-and-types", "checkbox-radio", "two-signatures", "label-cell", "list-table",
            "nested-table", "header-footer-landscape", "controls-alternate", "mau01", "mau02", "mau03"})
    void upgradesV2FixtureToContentControls(String name) throws Exception {
        byte[] original = fixture(name, "original.docx"), compiled = fixture(name, "compiled.docx");
        var fields = v2.validate(original, compiled, Arrays.asList(JSON.readValue(fixture(name, "fields.json"), MarkerFieldSchema[].class)));

        var result = migrator.migrate(compiled, fields);
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        assertTrue(result.converted() > 0);
        assertEquals(List.of(), new DocxMarkerInspector().inspect(result.docx()), "không còn marker {{…}}");
        var accepted = v3.validate(original, result.docx(), result.fields());
        assertEquals(fields.stream().map(MarkerFieldSchema::name).toList(), accepted.stream().map(MarkerFieldSchema::name).toList());

        byte[] out = fill.fill(result.docx(), result.fields(), sample(fields), false, true);
        String xml = documentXml(out);
        assertFalse(xml.contains("w:val=\"kltn:"), "bản xuất không còn content control");
        assertFalse(xml.replaceAll("(?s)<mc:Fallback>.*?</mc:Fallback>", "").contains("{{"), "không còn marker (bản dự phòng mc:Fallback giữ nguyên như v2)");
        if (fields.stream().anyMatch(f -> f.type().equals("text"))) assertTrue(xml.contains("Giá trị mẫu"), "giá trị được điền");
    }

    @Test void datePartsKeepTheirSeparateDayMonthYear() throws Exception {
        String body = "<w:p><w:r><w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">ngày {{date:ngay_ky:day}} tháng {{date:ngay_ky:month}}</w:t></w:r>"
                + "<w:r><w:t xml:space=\"preserve\"> năm {{date:ng</w:t></w:r><w:r><w:t>ay_ky:year}}.</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t xml:space=\"preserve\">Đồng ý {{check:dong_y}}</w:t></w:r></w:p>";
        byte[] compiled = SdtFillServiceTest.rewriteRoot(SdtEngineTest.docx(body));
        var fields = List.of(new MarkerFieldSchema("ngay_ky", "Ngày ký", "date", null, null, null, null, null, null, null, 1.0),
                new MarkerFieldSchema("dong_y", "Đồng ý", "checkbox", null, null, null, null, null, null, null, 1.0));
        var result = migrator.migrate(compiled, fields);
        assertEquals(4, result.converted());
        String xml = documentXml(result.docx());
        assertTrue(xml.contains("<w:i/>"), "giữ định dạng chữ nghiêng của marker");
        byte[] out = fill.fill(result.docx(), fields, Map.of("ngay_ky", "2026-11-08", "dong_y", true), true, true);
        String text = DocxXml.text(DocxXml.open(out).doc(DocxXml.DOCUMENT).getDocumentElement());
        assertTrue(text.contains("ngày 08 tháng 11 năm 2026."), text);
        assertTrue(text.contains("Đồng ý ☒"), text);
    }

    static Map<String, Object> sample(List<MarkerFieldSchema> fields) throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();
        for (var f : fields) {
            Object v = value(f);
            if (v != null) values.put(f.name(), v);
        }
        return values;
    }

    static Object value(MarkerFieldSchema f) throws Exception {
        return switch (f.type()) {
            case "table" -> {
                Map<String, Object> row = new LinkedHashMap<>();
                for (var c : f.columns()) { Object v = value(c); if (v != null) row.put(c.name(), v); }
                yield List.of(row, row);
            }
            case "date" -> "2026-11-08";
            case "number", "currency" -> "1234";
            case "tel" -> "0901234567";
            case "email" -> "mau@iuh.edu.vn";
            case "idNumber" -> "012345678901";
            case "select", "radio" -> f.optionKeys() != null && !f.optionKeys().isEmpty() ? f.optionKeys().getFirst() : null;
            case "checkbox" -> f.optionKeys() != null && !f.optionKeys().isEmpty() ? List.of(f.optionKeys().getFirst()) : Boolean.TRUE;
            case "signature", "image" -> SdtFillServiceTest.png();
            case "file" -> null;
            default -> "Giá trị mẫu";
        };
    }
}
