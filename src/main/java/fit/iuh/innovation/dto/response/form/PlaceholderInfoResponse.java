package fit.iuh.innovation.dto.response.form;

import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Response DTO representing a single placeholder detected in a .docx template.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PlaceholderInfoResponse {

    /** The raw placeholder text as found in the document */
    String rawPlaceholder;

    /** The cleaned key extracted from inside the delimiters */
    String cleanKey;

    /** Normalized field key suggestion (camelCase, ASCII-safe) */
    String suggestedFieldKey;

    /** Detected syntax: "CURLY_BRACES" or "SQUARE_BRACKETS" */
    String syntax;

    /** Where found: "PARAGRAPH", "TABLE_CELL", "HEADER", "FOOTER" */
    String contextType;
}
