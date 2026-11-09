package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MarkerTemplateValidatorTest {
    static final ObjectMapper JSON = new ObjectMapper();
    final MarkerTemplateValidator validator = new MarkerTemplateValidator();
    @Test void rejectsInvalidValidationPatternsAndOutputFormatsBeforeSave() throws Exception {
        byte[] original = docx("Source"), compiled = docx("{{value}}");
        var badRegex = new MarkerFieldSchema("value", "Value", "text", null, null, null, null, "[", null, null, 1.0);
        var badDate = new MarkerFieldSchema("value", "Value", "date", null, null, null, null, null, "yyyy-MM-dd'", null, 1.0);
        var badDecimal = new MarkerFieldSchema("value", "Value", "currency", null, null, null, null, null, "#.#.#", null, 1.0);
        for (var field : List.of(badRegex, badDate, badDecimal)) assertThrows(MarkerTemplateValidationException.class,
            () -> validator.validate(original, compiled, List.of(field)));
    }
    @Test void prefillSourcesAreKeptAndValidated() {
        var validator = new MarkerTemplateValidator();
        var name = new MarkerFieldSchema("ho_ten", "Họ tên", "text", null, null, null, null, null, null, null, 1.0, null, "user_data", "fullName");
        var day = new MarkerFieldSchema("ngay", "Ngày", "date", null, null, null, null, null, null, null, 1.0, null, "current_date", null);
        var normalized = validator.normalize(List.of(name, day));
        assertEquals("user_data", normalized.get(0).smartType());
        assertEquals("fullName", normalized.get(0).userFieldKey());
        assertEquals("current_date", normalized.get(1).smartType());
        for (var bad : List.of(
                new MarkerFieldSchema("a", "A", "text", null, null, null, null, null, null, null, 1.0, null, "user_data", "password"),
                new MarkerFieldSchema("a", "A", "text", null, null, null, null, null, null, null, 1.0, null, "current_date", null),
                new MarkerFieldSchema("a", "A", "signature", null, null, null, null, null, null, null, 1.0, null, "user_data", "fullName"),
                new MarkerFieldSchema("a", "A", "text", null, null, null, null, null, null, null, 1.0, null, null, "fullName"),
                new MarkerFieldSchema("a", "A", "text", null, null, null, null, null, null, null, 1.0, null, "weather", null)))
            assertThrows(fit.iuh.shared.exception.MarkerTemplateValidationException.class, () -> validator.normalize(List.of(bad)), bad.toString());
    }
    @Test void ordinaryImageSlotsRetainWidthAndAlignmentConfiguration() throws Exception {
        var schema = fields("two-signatures").stream().map(f -> new MarkerFieldSchema(f.name(), f.label(), "image",
            f.required(), null, null, null, null, null, f.signature(), f.confidence())).toList();
        assertEquals(2, validator.validate(fixture("two-signatures", "original.docx"), fixture("two-signatures", "compiled.docx"), schema).size());
    }
    @Test void documentWithoutConfirmedFieldsCannotBePublishedAsMarkerTemplate() throws Exception {
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(
            fixture("existing-images", "original.docx"), fixture("existing-images", "compiled.docx"), List.of()));
    }
    static byte[] fixture(String name, String file) throws Exception {
        try (var input = MarkerTemplateValidatorTest.class.getResourceAsStream("/docx-marker/" + name + "/" + file)) {
            assertNotNull(input, name + "/" + file); return input.readAllBytes();
        }
    }
    static List<MarkerFieldSchema> fields(String name) throws Exception {
        return Arrays.asList(JSON.readValue(fixture(name, "fields.json"), MarkerFieldSchema[].class));
    }
    static byte[] docx(String... paragraphs) throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            for (var text : paragraphs) doc.createParagraph().createRun().setText(text);
            doc.write(out); return out.toByteArray();
        }
    }
    static MarkerFieldSchema field(String name, String type) {
        return new MarkerFieldSchema(name, name, type, null, null, null, null, null, null, null, 1.0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"split-runs", "leaders-and-types", "checkbox-radio", "two-signatures", "label-cell", "list-table", "nested-table", "header-footer-landscape", "controls-alternate", "mau01", "mau02", "mau03"})
    void acceptsFrontendCompiledContract(String name) throws Exception {
        var fields = fields(name);
        var normalized = validator.validate(fixture(name, "original.docx"), fixture(name, "compiled.docx"), fields);
        assertEquals(fields.stream().map(MarkerFieldSchema::name).toList(), normalized.stream().map(MarkerFieldSchema::name).toList());
        if (name.equals("checkbox-radio")) assertEquals(List.of("nam", "nu"), normalized.get(1).optionKeys());
    }

    @Test void reportsBothDirectionsOfSchemaMismatch() throws Exception {
        var error = assertThrows(MarkerTemplateValidationException.class,
                () -> validator.validate(docx("Source"), docx("{{unknown}}"), List.of(field("missing", "text"))));
        assertTrue(error.getMessage().contains("unknown"));
        assertTrue(error.getMessage().contains("missing"));
    }
    @Test void supportsMarkersAcrossRunsWithoutChangingBytes() throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            var p = doc.createParagraph(); p.createRun().setText("{{ho"); p.createRun().setText("_ten}}"); doc.write(out);
            byte[] bytes = out.toByteArray(); byte[] copy = bytes.clone();
            validator.validate(docx("Source"), bytes, List.of(field("ho_ten", "text")));
            assertArrayEquals(copy, bytes);
        }
    }
    @Test void rejectsWrongSignatureTypeAndUnknownRadioOption() throws Exception {
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), docx("{{sig:x}}"), List.of(field("x", "text"))));
        var radio = new MarkerFieldSchema("x", "x", "radio", null, List.of("Nam", "Nữ"), null, null, null, null, null, 1.0);
        var error = assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), docx("{{check:x:unknown}}"), List.of(radio)));
        assertTrue(error.getMessage().contains("unknown"));
    }
    @Test void rejectsDuplicatesMalformedMarkersAndUnsupportedSchema() throws Exception {
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), docx("{{x}}"), List.of(field("x", "text"), field("x", "text"))));
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), docx("{{open"), List.of(field("x", "text"))));
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), docx("{{x}}"), List.of(field("x", null))));
        assertThrows(MarkerTemplateValidationException.class, () -> validator.validate("invalid".getBytes(), docx("{{x}}"), List.of(field("x", "text"))));
    }
    @Test void rejectsTableMarkersInDifferentRows() throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            var table = doc.createTable(2, 1);
            table.getRow(0).getCell(0).setText("{{#table:rows}}{{rows.name}}");
            table.getRow(1).getCell(0).setText("{{/table:rows}}");
            doc.write(out);
            var schema = new MarkerFieldSchema("rows", "Rows", "table", null, null, null, List.of(field("name", "text")), null, null, null, 1.0);
            assertThrows(MarkerTemplateValidationException.class, () -> validator.validate(docx("Source"), out.toByteArray(), List.of(schema)));
        }
    }
    @Test void sharedSchemaMatchesJavaDtoAndFrontendCopy() throws Exception {
        byte[] contract;
        try (var in = getClass().getResourceAsStream("/template/template-marker-schema.v1.json")) { contract = Objects.requireNonNull(in).readAllBytes(); }
        var schema = JSON.readTree(contract);
        Set<String> properties = new HashSet<>();
        schema.path("$defs").path("Field").path("properties").propertyNames().forEach(properties::add);
        assertEquals(new HashSet<>(Arrays.stream(MarkerFieldSchema.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList()), properties);
        List<String> types = new ArrayList<>();
        schema.path("$defs").path("Field").path("properties").path("type").path("enum").forEach(n -> types.add(n.asText()));
        assertEquals(MarkerTemplateValidator.TYPES, types);
        Path frontend = Path.of("../KLTN-FE/src/lib/docx-scan/template-marker-schema.v1.json");
        if (Files.exists(frontend)) assertEquals(schema, JSON.readTree(Files.readAllBytes(frontend)));
    }
    @Test void optionKeysMatchVietnameseSlugAndCollisionRules() {
        assertEquals(List.of("dang", "dang_2", "field_12_thang"), MarkerTemplateValidator.optionKeys(List.of("Đặng", "Dang", "12 tháng")));
    }
}
