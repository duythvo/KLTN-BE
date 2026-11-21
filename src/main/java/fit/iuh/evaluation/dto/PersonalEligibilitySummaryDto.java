package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalEligibilitySummaryDto {
    String userId;
    String personalId;
    String fullName;
    String periodId;
    PersonalEvaluationSnapshot snapshot;
    EligibilityResult ldttResult;
    EligibilityResult cstdcsResult;
    AwardTitle highestEligibleTitle;
    /**
     * LĐTT thẩm định với giả định mức "Hoàn thành xuất sắc nhiệm vụ": nếu vẫn INELIGIBLE thì lý do không phụ thuộc
     * mức tự xếp loại (kỷ luật, tháng C/D, mới tuyển dưới 6 tháng, không đủ 11 tháng A) — cán bộ không thể đăng ký danh hiệu.
     */
    EligibilityResult emulationGateResult;
    /** 12 tháng của năm học theo thứ tự T8 → T7. */
    List<MonthlyRatingItemDto> monthlyRatings;
    /** Sáng kiến được công nhận cấp Trường trong năm học (tác giả chính hoặc đồng tác giả) — điền sẵn Mẫu 6. */
    List<fit.iuh.innovation.service.innovation.InnovationQueryService.ApprovedInnovation> approvedInnovations;
}
