package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UnitPrecheckSummaryDto {

    String departmentId;
    String departmentName;
    String periodId;
    Integer totalStaff;
    Integer submittedStaffCount;
    /** Hồ sơ đã được trưởng đơn vị duyệt — danh sách bình xét thi đua cá nhân. */
    Integer approvedStaffCount;
    /** Hồ sơ đã nộp nhưng chưa duyệt (chờ chi bộ / chờ trưởng đơn vị) — bị loại khi chốt danh sách. */
    Integer pendingApprovalCount;
    /** Hồ sơ đang bị trả về chờ cán bộ nộp lại. */
    Integer returnedCount;
    /** Hạn duyệt hồ sơ (chốt danh sách bình xét). */
    java.util.Date reviewDeadline;
    /** Danh sách đã chốt (qua hạn duyệt) — được phép họp, bỏ phiếu. */
    Boolean listFrozen;
    Integer eligibleLdttCount;
    Integer cstdcsQuota;

    // Kỷ luật & Khống chế
    String maxDisciplineSeverity;
    Boolean isRatingCapped;
    AnnualEvaluationRating ratingCap;
    String capReason;

    // Điều kiện tập thể
    Boolean unitEligibleLdtt;
    Boolean unitEligibleLdxs;
    List<String> collectiveFailedReasons;

    /** Mức độ hoàn thành nhiệm vụ của đơn vị dùng để xét (thẩm định nếu có, nếu chưa thì đề xuất). */
    AnnualEvaluationRating unitRating;
    /** Số cá nhân đạt CSTĐCS theo Eligibility Engine (trong hồ sơ đã nộp có đăng ký). */
    Integer eligibleCstdcsCount;
    /** Kết quả thẩm định CV 882 đầy đủ (status, failedReasons, pendingReasons, metrics). */
    EligibilityResult unitLdttResult;
    EligibilityResult unitLdxsResult;

    /** Mẫu 07 — Tiêu chí II.1 "Kết quả đánh giá VC, NLĐ" do hệ thống tính: mức "1.1"…"1.4" (null nếu không thuộc mức nào). */
    String criteriaII1Level;
    /** Điểm II.1 (60 / 50 / 30 / 0). */
    Integer criteriaII1Score;
    /** Căn cứ: tỷ lệ, kỷ luật… */
    String criteriaII1Reason;
}

