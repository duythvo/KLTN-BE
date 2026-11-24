package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PartyCellReviewRequestDto {

    @NotBlank(message = "evaluationId không được để trống")
    String evaluationId;

    /** Không còn nhập trực tiếp — backend ghép từ 4 mục con bên dưới. */
    String politicalMoralAssessment;

    @NotBlank(message = "Nhận xét \"Về tư tưởng chính trị\" không được để trống")
    String politicalIdeology;

    @NotBlank(message = "Nhận xét \"Về phẩm chất đạo đức, lối sống\" không được để trống")
    String ethicsLifestyle;

    @NotBlank(message = "Nhận xét \"Về ý thức tổ chức kỷ luật\" không được để trống")
    String disciplineAwareness;

    @NotBlank(message = "Nhận xét \"Tác phong, lề lối làm việc\" không được để trống")
    String workStyle;


    String dutyAssessment;

    @NotBlank(message = "Nhận xét về năng lực lãnh đạo, quản lý không được để trống")
    String leadershipAssessment;

    String weaknesses;
    /** Biến mới của mẫu Mẫu 03 (form sinh theo mẫu). */
    java.util.Map<String, Object> extraValues;



    String signatureUrl;
}

