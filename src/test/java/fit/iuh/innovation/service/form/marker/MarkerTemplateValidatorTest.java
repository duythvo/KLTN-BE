package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * Field rules of a template schema (the Word content controls themselves are checked by
 * SdtTemplateValidator).
 */
class MarkerTemplateValidatorTest {
    static final ObjectMapper JSON = new ObjectMapper();
    final MarkerTemplateValidator validator = new MarkerTemplateValidator();

    @Test
    void placeholdersSurviveNormalizationAndJsonRoundTripIncludingChildFields() throws Exception {
        var hint = "Nhập họ và tên đầy đủ";
        var field =
                new MarkerFieldSchema(
                        "name", "Họ tên", "text", null, null, null, null, null, null, null, 1.0,
                        null, null, null, null, hint);
        var group =
                new MarkerFieldSchema(
                        "items",
                        "Items",
                        "repeat",
                        null,
                        null,
                        null,
                        List.of(field),
                        null,
                        null,
                        null,
                        1.0);
        var table =
                new MarkerFieldSchema(
                        "rows",
                        "Rows",
                        "table",
                        null,
                        null,
                        null,
                        List.of(field),
                        null,
                        null,
                        null,
                        1.0);
        var normalized = validator.normalize(List.of(field, group, table));
        var saved = JSON.readValue(JSON.writeValueAsString(normalized), MarkerFieldSchema[].class);
        assertEquals(hint, saved[0].placeholder());
        assertEquals(hint, saved[1].columns().getFirst().placeholder());
        assertEquals(hint, saved[2].columns().getFirst().placeholder());
        var old =
                JSON.readValue(
                        "{\"name\":\"name\",\"label\":\"Name\",\"type\":\"text\",\"confidence\":1}",
                        MarkerFieldSchema.class);
        assertNull(validator.normalize(List.of(old)).getFirst().placeholder());
        var tooLong =
                new MarkerFieldSchema(
                        "name",
                        "Name",
                        "text",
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
                        "x".repeat(2001));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.normalize(List.of(tooLong)));
    }

    @Test
    void rejectsInvalidValidationPatternsAndOutputFormatsBeforeSave() {
        var badRegex =
                new MarkerFieldSchema(
                        "value", "Value", "text", null, null, null, null, "[", null, null, 1.0);
        var badDate =
                new MarkerFieldSchema(
                        "value",
                        "Value",
                        "date",
                        null,
                        null,
                        null,
                        null,
                        null,
                        "yyyy-MM-dd'",
                        null,
                        1.0);
        var badDecimal =
                new MarkerFieldSchema(
                        "value",
                        "Value",
                        "currency",
                        null,
                        null,
                        null,
                        null,
                        null,
                        "#.#.#",
                        null,
                        1.0);
        for (var field : List.of(badRegex, badDate, badDecimal))
            assertThrows(
                    MarkerTemplateValidationException.class,
                    () -> validator.normalize(List.of(field)));
    }

    @Test
    void prefillSourcesAreKeptAndValidated() {
        var validator = new MarkerTemplateValidator();
        var name =
                new MarkerFieldSchema(
                        "ho_ten",
                        "Họ tên",
                        "text",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        1.0,
                        null,
                        "user_data",
                        "fullName");
        var day =
                new MarkerFieldSchema(
                        "ngay",
                        "Ngày",
                        "date",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        1.0,
                        null,
                        "current_date",
                        null);
        var normalized = validator.normalize(List.of(name, day));
        assertEquals("user_data", normalized.get(0).smartType());
        assertEquals("fullName", normalized.get(0).userFieldKey());
        assertEquals("current_date", normalized.get(1).smartType());
        for (var bad :
                List.of(
                        new MarkerFieldSchema(
                                "a",
                                "A",
                                "text",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                1.0,
                                null,
                                "user_data",
                                "password"),
                        new MarkerFieldSchema(
                                "a",
                                "A",
                                "text",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                1.0,
                                null,
                                "current_date",
                                null),
                        new MarkerFieldSchema(
                                "a",
                                "A",
                                "signature",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                1.0,
                                null,
                                "user_data",
                                "fullName"),
                        new MarkerFieldSchema(
                                "a",
                                "A",
                                "text",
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
                                "fullName"),
                        new MarkerFieldSchema(
                                "a", "A", "text", null, null, null, null, null, null, null, 1.0,
                                null, "weather", null)))
            assertThrows(
                    fit.iuh.shared.exception.MarkerTemplateValidationException.class,
                    () -> validator.normalize(List.of(bad)),
                    bad.toString());
    }

    @Test
    void sharedSchemaMatchesJavaDtoAndFrontendCopy() throws Exception {
        byte[] contract;
        try (var in = getClass().getResourceAsStream("/template/template-marker-schema.v1.json")) {
            contract = Objects.requireNonNull(in).readAllBytes();
        }
        var schema = JSON.readTree(contract);
        Set<String> properties = new HashSet<>();
        schema.path("$defs")
                .path("Field")
                .path("properties")
                .propertyNames()
                .forEach(properties::add);
        assertEquals(
                new HashSet<>(
                        Arrays.stream(MarkerFieldSchema.class.getRecordComponents())
                                .map(java.lang.reflect.RecordComponent::getName)
                                .toList()),
                properties);
        List<String> types = new ArrayList<>();
        schema.path("$defs")
                .path("Field")
                .path("properties")
                .path("type")
                .path("enum")
                .forEach(n -> types.add(n.asText()));
        assertEquals(MarkerTemplateValidator.TYPES, types);
    }

    static MarkerFieldSchema field(
            String type, Double min, Double max, MarkerFieldSchema.Signer signer) {
        return new MarkerFieldSchema(
                "f", "F", type, null, null, null, null, null, null, null, 1.0, null, null, null,
                null, null, null, min, max, "score", signer);
    }

    @Test
    void sectionSurvivesSaveRoundTrip() throws Exception {
        var sent =
                JSON.readValue(
                        "[{\"name\":\"a\",\"label\":\"A\",\"type\":\"text\",\"confidence\":1.0,\"section\":\"  I. Thông tin chung \"},"
                                + "{\"name\":\"b\",\"label\":\"B\",\"type\":\"text\",\"confidence\":1.0,\"section\":\"  \"}]",
                        MarkerFieldSchema[].class);
        var stored = JSON.readTree(JSON.valueToTree(validator.normalize(List.of(sent))).toString());
        assertEquals("I. Thông tin chung", stored.get(0).get("section").asText());
        assertTrue(stored.get(1).get("section") == null || stored.get(1).get("section").isNull());
    }

    @Test
    void boundsAndSignersAreKeptAndChecked() throws Exception {
        var score = validator.normalize(List.of(field("number", 0.0, 20.0, null))).getFirst();
        var saved = JSON.readValue(JSON.writeValueAsString(score), MarkerFieldSchema.class);
        assertEquals(20.0, saved.max());
        assertEquals("score", saved.preset());
        var values = new MarkerValueValidator();
        assertDoesNotThrow(() -> values.validate(List.of(score), Map.of("f", "20"), false));
        var tooHigh =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () -> values.validate(List.of(score), Map.of("f", "21"), false));
        assertEquals(List.of("f: phải trong khoảng 0 – 20"), tooHigh.getIssues());

        var signer = new MarkerFieldSchema.Signer("UNIT_ROLE", "QUAN_TRI_VIEN_KHOA", 2);
        assertEquals(
                signer,
                validator
                        .normalize(List.of(field("signature", null, null, signer)))
                        .getFirst()
                        .signer());
        for (var bad :
                List.of(
                        field("text", 0.0, null, null),
                        field("number", 5.0, 1.0, null),
                        field("text", null, null, signer),
                        field(
                                "signature",
                                null,
                                null,
                                new MarkerFieldSchema.Signer("UNIT_ROLE", null, 1)),
                        field(
                                "signature",
                                null,
                                null,
                                new MarkerFieldSchema.Signer("CREATOR", null, 0))))
            assertThrows(
                    MarkerTemplateValidationException.class,
                    () -> validator.normalize(List.of(bad)),
                    bad.toString());
    }

    @Test
    void optionKeysMatchVietnameseSlugAndCollisionRules() {
        assertEquals(
                List.of("dang", "dang_2", "field_12_thang"),
                MarkerTemplateValidator.optionKeys(List.of("Đặng", "Dang", "12 tháng")));
    }
}
