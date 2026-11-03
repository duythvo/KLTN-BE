package fit.iuh.innovation.dto.request.form;

import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class TemplateFieldSaveRequest {

    @NotBlank
    String templateId;

    @NotBlank
    String fieldKey;

    @NotBlank
    String label;

    @NotNull
    TemplateFieldDataType dataType;

    // --- TEXT / NUMBER / DATE fields ---
    @Min(0)
    Integer paragraphIndex;

    @Min(0)
    Integer runIndex;

    @Min(0)
    Integer startOffset;

    @Min(0)
    Integer endOffset;

    // --- TABLE fields ---
    Integer tableIndex;
    Integer tableRowIndex;
    String tableColumns; // JSON: [{"key":"name","label":"Họ và tên"}]
}
