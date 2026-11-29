package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalEvaluationResponseDto {
    String id;
    String periodId;
    String academicYear;
    String periodName;
    String userId;
    String personalId;
    String fullName;
    String departmentName;
    EvaluationFormType formType;
    PersonalEvaluationStatus status;
    AnnualEvaluationRating selfRating;
    List<String> registeredTitles;
    /** Danh hiệu đơn vị đề nghị sau bình xét (khoa đã nộp hồ sơ); null = khoa chưa nộp. Không được bầu CSTĐCS thì chỉ còn LĐTT. */
    List<String> unitTitles;
    String strengths;
    String weaknesses;
    String remedies;
    String criteriaScoresJson;

    Boolean isProxy;
    String proxyUserId;
    String proxyUserName;
    String proxySignatureScanUrl;

    Boolean isManager;
    Boolean isPartyMember;
    String returnReason;
    AnnualEvaluationRating unitRating;
    String unitRatingNote;
    String leaderComment;
    AnnualEvaluationRating schoolRating;
    String schoolComment;
    String schoolRatingNote;

    String signatureUrl;
    /** Mẫu 6: chữ ký và họ tên Trưởng đơn vị (có khi người này được đơn vị bầu CSTĐCS và đã hoàn thành họp). */
    String leaderSignatureUrl;
    String leaderSignerName;
    Date signedAt;
    String cstdcsReportJson;
    /** "Thông tin bổ sung" (ô nhập tự sinh từ mẫu V3). */
    java.util.Map<String, Object> extraValues;

    Date submittedAt;
    Date createdAt;
    Date updatedAt;


    // Điều kiện bình xét thi đua & Kỷ luật (Phục vụ UI/UX & Data Integrity)
    Integer workingMonths;
    /** Ngày tuyển dụng (hiện trên trang kê khai để biết vì sao thiếu tháng). */
    java.time.LocalDate hireDate;
    /** Số tháng của năm học đã có kết quả bình xét (chỉ để hiển thị, không còn chặn kê khai). */
    Integer ratedMonths;
    Boolean isUnderSixMonths;
    Boolean hasActiveDiscipline;
    String activeDisciplineReason;
    Boolean isEligibleForEmulation;
    String emulationIneligibleReason;
    Long countMonthsA;
    Long countMonthsB;
    Long countMonthsC;
    Long countMonthsD;

    /** Lưới 12 tháng của năm học (T8 → T7); ô chưa có kết quả có grade = null. */
    List<MonthlyRatingItemDto> monthlyRatings;
    /** Kết quả thẩm định CV 882 theo mức tự xếp loại đã lưu (status, failedReasons, pendingReasons, basis). */
    EligibilityResult ldttResult;
    EligibilityResult cstdcsResult;
    /** Sáng kiến được công nhận cấp Trường trong năm học (tác giả chính hoặc đồng tác giả) — điền sẵn Mẫu 6. */
    List<fit.iuh.innovation.service.innovation.InnovationQueryService.ApprovedInnovation> approvedInnovations;

    // ── Khóa thao tác theo mốc hạn (tính ở backend — DossierWindowPolicy) ──
    /** Cán bộ còn được sửa / nộp hồ sơ không (nháp: đến hạn cá nhân; bị trả về: đến hạn duyệt). */
    Boolean editable;
    /** Lý do không sửa được (null khi editable). */
    String editLockReason;
    /** Hạn duyệt hồ sơ (chốt danh sách bình xét) của đợt. */
    Date reviewDeadline;

    // ── Duyệt hồ sơ (trưởng đơn vị) ──
    Date approvedAt;
    /** Trưởng đơn vị có thể bấm Duyệt hồ sơ này ngay bây giờ không. */
    Boolean approvable;
    /** Lý do chưa duyệt được (đã chốt danh sách...). */
    String approveBlockReason;
    /** Còn được trả về không (chưa chốt danh sách và hồ sơ đang ở trạng thái đã nộp / đã duyệt). */
    Boolean returnable;

    /** Lịch sử xử lý hồ sơ (chỉ có ở API xem chi tiết, không có ở danh sách). */
    List<EvaluationActionLogDto> history;
}

