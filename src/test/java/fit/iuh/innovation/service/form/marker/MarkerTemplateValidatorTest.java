package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Field rules of a template schema (the Word content controls themselves are checked by SdtTemplateValidator). */
class MarkerTemplateValidatorTest {
    static final ObjectMapper JSON = new ObjectMapper();
    final MarkerTemplateValidator validator = new MarkerTemplateValidator();
    @Test void rejectsInvalidValidationPatternsAndOutputFormatsBeforeSave() {
        var badRegex = new MarkerFieldSchema("value", "Value", "text", null, null, null, null, "[", null, null, 1.0);
        var badDate = new MarkerFieldSchema("value", "Value", "date", null, null, null, null, null, "yyyy-MM-dd'", null, 1.0);
        var badDecimal = new MarkerFieldSchema("value", "Value", "currency", null, null, null, null, null, "#.#.#", null, 1.0);
        for (var field : List.of(badRegex, badDate, badDecimal)) assertThrows(MarkerTemplateValidationException.class,
            () -> validator.normalize(List.of(field)));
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
    }
    @Test void optionKeysMatchVietnameseSlugAndCollisionRules() {
        assertEquals(List.of("dang", "dang_2", "field_12_thang"), MarkerTemplateValidator.optionKeys(List.of("Đặng", "Dang", "12 tháng")));
    }
}
