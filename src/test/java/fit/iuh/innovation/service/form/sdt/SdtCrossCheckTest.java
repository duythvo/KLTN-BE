package fit.iuh.innovation.service.form.sdt;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import tools.jackson.databind.ObjectMapper;

/**
 * Cross-checks between the frontend editor and the backend engine (run on demand):
 *
 * <pre>
 *   -Dv3.export=&lt;input.docx&gt;   writes analysis.json + table-applied.docx next to the input (browser test fixtures)
 *   -Dv3.check=&lt;dir&gt;           validates and fills dir/compiled.docx with dir/metadata.json captured from the browser
 * </pre>
 */
class SdtCrossCheckTest {
    static final ObjectMapper JSON = new ObjectMapper();
    final TableClassifier classifier = new TableClassifier();
    final SdtInspector inspector = new SdtInspector();

    @Test
    @EnabledIfSystemProperty(named = "v3.export", matches = ".+")
    void exportBrowserFixtures() throws Exception {
        Path input = Path.of(System.getProperty("v3.export"));
        byte[] docx = Files.readAllBytes(input);
        var tables = classifier.analyze(docx);
        var controls = inspector.inspect(docx);
        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("tables", tables);
        analysis.put("controls", List.of());
        analysis.put("problems", inspector.problems(controls));
        Files.writeString(input.resolveSibling("analysis.json"), JSON.writeValueAsString(analysis));
        var data =
                tables.stream()
                        .filter(TableClassifier.TableAnalysis::dataTable)
                        .findFirst()
                        .orElseThrow();
        var applied =
                new TableFieldTransformer(classifier)
                        .apply(docx, data.index(), data.tableKey(), null);
        Files.write(input.resolveSibling("table-applied.docx"), applied.docx());
    }

    @Test
    @EnabledIfSystemProperty(named = "v3.check", matches = ".+")
    void validateAndFillBrowserOutput() throws Exception {
        Path dir = Path.of(System.getProperty("v3.check"));
        byte[] compiled = Files.readAllBytes(dir.resolve("compiled.docx"));
        var metadata = JSON.readTree(Files.readAllBytes(dir.resolve("metadata.json")));
        assertEquals("v3", metadata.get("engineVersion").asText());
        var fields =
                Arrays.asList(JSON.treeToValue(metadata.get("fields"), MarkerFieldSchema[].class));
        var validator = new SdtTemplateValidator(new MarkerTemplateValidator(), inspector);
        var normalized = validator.validate(compiled, compiled, fields);

        Map<String, Object> values = new HashMap<>();
        for (var f : normalized) {
            switch (f.type()) {
                case "signature", "image" -> values.put(f.name(), SdtFillServiceTest.png());
                case "table" -> {
                    Map<String, Object> row = new HashMap<>();
                    f.columns()
                            .forEach(
                                    c ->
                                            row.put(
                                                    c.name(),
                                                    c.type().equals("number")
                                                            ? "1"
                                                            : "Giá trị " + c.name()));
                    values.put(f.name(), List.of(row, row));
                }
                case "date" -> values.put(f.name(), "2026-11-08");
                case "radio", "select" -> values.put(f.name(), f.optionKeys().getFirst());
                case "checkbox" ->
                        values.put(
                                f.name(),
                                f.optionKeys() == null
                                        ? Boolean.TRUE
                                        : List.of(f.optionKeys().getFirst()));
                case "number", "currency" -> values.put(f.name(), "1234");
                default -> values.put(f.name(), "Giá trị " + f.name());
            }
        }
        var fill = new SdtFillServiceImpl(validator, new MarkerValueValidator(), inspector);
        byte[] out = fill.fill(compiled, normalized, values, true, true);
        Files.write(dir.resolve("filled.docx"), out);
        assertTrue(inspector.inspect(out).isEmpty());
        String text = DocxXml.text(DocxXml.open(out).doc(DocxXml.DOCUMENT).getDocumentElement());
        for (var f : normalized)
            if (!Set.of(
                            "signature",
                            "image",
                            "table",
                            "radio",
                            "checkbox",
                            "date",
                            "number",
                            "currency")
                    .contains(f.type()))
                assertTrue(text.contains("Giá trị " + f.name()), "thiếu giá trị " + f.name());
        // "ngày … tháng … năm …" lines: one date variable, one control per part (dd / MM / yyyy)
        if (normalized.stream().anyMatch(f -> f.name().startsWith("ngay_ky")))
            assertTrue(
                    text.replaceAll("\\s+", " ").contains("ngày 08 tháng 11 năm 2026"),
                    "ngày ký điền từng phần: " + text);
    }
}
