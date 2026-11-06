package fit.iuh.innovation.entity.enums;

/**
 * Data type for a run-level {@link fit.iuh.innovation.entity.TemplateField}.
 * This is a subset of {@link FieldTypeEnum} focused on the types
 * supported by the highlight-to-field engine.
 */
public enum TemplateFieldDataType {
    /** Plain text value — single-line string */
    TEXT,
    /** Numeric value (integer or decimal) */
    NUMBER,
    /** Date value (ISO-8601 string from the FE) */
    DATE,
    /** Repeating table — value is List&lt;Map&lt;String, Object&gt;&gt; */
    TABLE,
    /** Digital signature or image file (e.g. 3x4 cm standard) */
    IMAGE,
    /** Attached document file (PDF, DOCX, ZIP, etc.) */
    FILE
}
