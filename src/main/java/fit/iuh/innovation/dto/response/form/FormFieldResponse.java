package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.FieldTypeEnum;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Response DTO for a configured form field.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FormFieldResponse {
    String id;
    String fieldKey;
    String label;
    FieldTypeEnum fieldType;
    Boolean required;
    Integer orderIndex;
    String placeholder;
    String description;
    String defaultValue;
    String options;
    String tableColumns;
}
