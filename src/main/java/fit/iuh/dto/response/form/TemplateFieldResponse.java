package fit.iuh.dto.response.form;

import fit.iuh.entity.enums.TemplateFieldDataType;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TemplateFieldResponse {
    String id;
    String fieldKey;
    String label;
    TemplateFieldDataType dataType;

    // TEXT/NUMBER/DATE
    int paragraphIndex;
    int runIndex;
    int startOffset;
    int endOffset;

    // TABLE
    Integer tableIndex;
    Integer tableRowIndex;
    String tableColumns;
}
