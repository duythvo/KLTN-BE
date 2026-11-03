package fit.iuh.innovation.dto.request.form;
import fit.iuh.shared.entity.User;

import fit.iuh.innovation.entity.enums.FieldTypeEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Request DTO for configuring a single form field after placeholder scanning.
 * Admin provides the field key (from scanned placeholder), a display label, and the type.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FormFieldConfigRequest {

    /** Unique key identifying this field (from placeholder scan or manual input) */
    @NotBlank(message = "Field key là bắt buộc")
    String fieldKey;

    /** Display label shown to the user in the form */
    @NotBlank(message = "Label là bắt buộc")
    String label;

    /** Type of input control (TEXT, TEXTAREA, TABLE, RICH_TEXT, etc.) */
    @NotNull(message = "Loại trường là bắt buộc")
    FieldTypeEnum fieldType;

    /** Whether this field is required */
    @Builder.Default
    Boolean required = false;

    /** Display order (lower = first) */
    Integer orderIndex;

    /** Raw placeholder text from the template (e.g. "{{ideaName}}" or "[Tên sáng kiến]") */
    String placeholder;

    /** Help text shown below the field */
    String description;

    /** Default value pre-filled in the form */
    String defaultValue;

    /**
     * JSON string of options for SELECT/DROPDOWN/RADIO types.
     * Format: [{"value": "opt1", "label": "Option 1"}, ...]
     */
    String options;

    /**
     * JSON string of column definitions for TABLE type.
     * Format: [{"key": "name", "label": "Họ và tên", "type": "TEXT"}, ...]
     */
    String tableColumns;
}
