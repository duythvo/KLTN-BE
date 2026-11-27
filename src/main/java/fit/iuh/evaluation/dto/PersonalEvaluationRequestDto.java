package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalEvaluationRequestDto {

    @NotBlank(message = "periodId không được để trống")
    String periodId;

    /** 2026-11-27: bỏ Mẫu 02 — backend luôn dùng Mẫu 01, trường này chỉ giữ để tương thích. */
    EvaluationFormType formType;

    @NotNull(message = "Mức tự đánh giá xếp loại chất lượng không được để trống")
    AnnualEvaluationRating selfRating;

    List<String> registeredTitles; // ["TITLE_LDTT_CN", "TITLE_CSTDCS"]

    String strengths;
    String weaknesses;
    String remedies;
    String criteriaScoresJson;

    // Chữ ký cá nhân & Báo cáo sáng kiến/CSTĐCS
    String signatureUrl;
    String cstdcsReportJson;

    /** "Thông tin bổ sung" (ô nhập tự sinh từ mẫu V3): tên biến → giá trị; null = giữ nguyên. */
    java.util.Map<String, Object> extraValues;

    // Tính năng nhập hộ (Proxy Input)
    Boolean isProxy;
    String proxyTargetUserId; // Khi Thư ký nhập hộ cho cán bộ nào đó
    String proxySignatureScanUrl; // File scan chữ ký xác nhận bắt buộc khi nộp hộ
}

