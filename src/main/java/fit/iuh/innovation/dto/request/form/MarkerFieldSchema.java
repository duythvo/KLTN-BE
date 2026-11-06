package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** JSON contract shared with template-marker-schema.v1.json and frontend FieldSchema. */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record MarkerFieldSchema(
        String name, String label, String type, Boolean required, List<String> options,
        List<String> optionKeys, List<MarkerFieldSchema> columns, String pattern, String format,
        Signature signature, Double confidence) {
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Signature(Double widthPt, String align) {}
}
