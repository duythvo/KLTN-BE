package fit.iuh.innovation.dto.request.form;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Request DTO representing a visual replacement made in the frontend editor.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class VisualReplacementRequest {

    /** The exact text that was highlighted, or the header row of a table */
    @NotBlank(message = "Nội dung gốc không được để trống")
    String originalText;

    /** The field key to replace with (e.g. "hoVaTen") */
    @NotBlank(message = "Field key không được để trống")
    String fieldKey;

    /** Type of replacement: TEXT, TABLE, or REPEATING */
    @NotBlank(message = "Loại thay thế không được để trống")
    String type;

    /** If true, the original text is removed. If false, the token is appended */
    Boolean replaceOriginal;

    /** Which occurrence of the originalText to replace (0-indexed). Null means replace all. */
    Integer occurrenceIndex;

    /** The text immediately before the target in the paragraph, for precise matching */
    String contextBefore;

    /** The text immediately after the target in the paragraph, for precise matching */
    String contextAfter;
}
