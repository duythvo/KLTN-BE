package fit.iuh.evaluation.engine;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.dto.UnitEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Động cơ Quy tắc Thẩm định Điều kiện Thi đua (Eligibility Engine).
 * <p>
 * Thiết kế: Pure Function (Hàm thuần) theo ADR-006.
 * - Không phụ thuộc Spring ApplicationContext
 * - Không gọi Database hay Service bên ngoài (Zero side-effects)
 * - Nhận dữ liệu bất biến (Snapshots) -> Trả về kết quả xác định (Deterministic output)
 */
public final class EligibilityEngine {

    private EligibilityEngine() {
        // Pure utility class, không tạo instance
    }

    /**
     * Thẩm định danh hiệu Lao động tiên tiến (Cá nhân).
     */
    public static EligibilityResult evaluatePersonalLdtt(PersonalEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        List<String> failedReasons = new ArrayList<>();
        Map<String, Object> metrics = new HashMap<>();

        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_CN, List.of("Dữ liệu đánh giá cá nhân trống (null)"), Map.of());
        }
        if (rules == null) {
            rules = RuleSetConfigSnapshot.defaultCv882();
        }

        // 1. Kiểm tra Xếp loại viên chức năm học
        AnnualEvaluationRating rating = snapshot.annualRating();
        metrics.put("annualRating", rating != null ? rating.name() : "CHUA_DANH_GIA");
        if (rating != null && rating != AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU && rating != AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU) {
            failedReasons.add("Xếp loại đánh giá viên chức năm học không đạt (yêu cầu từ Hoàn thành tốt nhiệm vụ trở lên)");
        }

        // 2. Kiểm tra Kỷ luật
        DisciplineSeverity discipline = snapshot.maxDisciplineSeverity() != null ? snapshot.maxDisciplineSeverity() : DisciplineSeverity.NONE;
        metrics.put("maxDisciplineSeverity", discipline.name());
        if (discipline.isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND)) {
            failedReasons.add("Cá nhân bị kỷ luật trong năm học (" + discipline.name() + ")");
        }

        // 3. Kiểm tra Thời gian công tác & Xếp loại tháng (MonthlyEmulationRating)
        int workingMonths = snapshot.workingMonths();
        metrics.put("workingMonths", workingMonths);

        if (workingMonths < 6) {
            failedReasons.add("Thời gian công tác trong năm học dưới 6 tháng (" + workingMonths + " tháng, không thuộc diện bình xét danh hiệu thi đua)");
        } else if (workingMonths < 11) {
            failedReasons.add("Thời gian công tác trong năm học chưa đủ 11 tháng (đạt " + workingMonths + "/11 tháng theo quy định xét danh hiệu thi đua)");
        }

        List<MonthlyRatingGrade> monthlyGrades = snapshot.monthlyRatings() != null ? snapshot.monthlyRatings() : List.of();
        long countA = monthlyGrades.stream().filter(g -> g == MonthlyRatingGrade.A).count();
        long countB = monthlyGrades.stream().filter(g -> g == MonthlyRatingGrade.B).count();
        long countC = monthlyGrades.stream().filter(g -> g == MonthlyRatingGrade.C).count();
        long countD = monthlyGrades.stream().filter(g -> g == MonthlyRatingGrade.D).count();

        metrics.put("countMonthsA", countA);
        metrics.put("countMonthsB", countB);
        metrics.put("countMonthsC", countC);
        metrics.put("countMonthsD", countD);

        if (!rules.allowAnyMonthCOrD() && (countC > 0 || countD > 0)) {
            failedReasons.add("Có " + (countC + countD) + " tháng bị xếp loại C hoặc D (quy chế cấm)");
        }

        // Kiểm tra số tháng A tối thiểu (chuẩn 11 tháng A theo phương án 3.2)
        int requiredMonthsA = rules.minMonthsANormal();
        metrics.put("requiredMonthsA", requiredMonthsA);

        if (countA < requiredMonthsA) {
            failedReasons.add("Không đủ số tháng xếp loại A (đạt " + countA + "/" + requiredMonthsA + " tháng)");
        }

        // 4. Kiểm tra Định mức Chuyên môn (đối với Giảng viên)
        if (snapshot.isFacultyMember()) {
            metrics.put("teachingQuotaMet", snapshot.teachingQuotaMet());
            metrics.put("nckhQuotaMet", snapshot.nckhQuotaMet());

            if (rules.requireTeachingQuotaMet() && !snapshot.teachingQuotaMet()) {
                failedReasons.add("Chưa hoàn thành định mức giờ giảng dạy theo quy định");
            }
            if (rules.requireNckhQuotaMet() && !snapshot.nckhQuotaMet()) {
                failedReasons.add("Chưa hoàn thành định mức giờ nghiên cứu khoa học (NCKH)");
            }
        }

        if (failedReasons.isEmpty()) {
            return EligibilityResult.success(AwardTitle.TITLE_LDTT_CN, metrics);
        }
        return EligibilityResult.failure(AwardTitle.TITLE_LDTT_CN, failedReasons, metrics);
    }

    /**
     * Thẩm định danh hiệu Chiến sĩ thi đua cơ sở (CSTĐCS).
     */
    public static EligibilityResult evaluatePersonalCstdcs(PersonalEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        List<String> failedReasons = new ArrayList<>();
        Map<String, Object> metrics = new HashMap<>();

        if (rules == null) {
            rules = RuleSetConfigSnapshot.defaultCv882();
        }

        // 1. Bắt buộc phải đạt danh hiệu Lao động tiên tiến
        EligibilityResult ldttResult = evaluatePersonalLdtt(snapshot, rules);
        metrics.putAll(ldttResult.metrics());
        metrics.put("ldttEligible", ldttResult.eligible());

        if (!ldttResult.eligible()) {
            failedReasons.add("Không đạt danh hiệu nền: Lao động tiên tiến (" + String.join("; ", ldttResult.failedReasons()) + ")");
        }

        // 2. Tiêu chuẩn thành tích theo Điều 23 Khoản 2 Luật TĐKT 2022 & CV 882:
        // Đạt Hoàn thành xuất sắc nhiệm vụ HOẶC Có Sáng kiến kinh nghiệm / Đề tài NCKH nghiệm thu đạt
        boolean isExcellent = snapshot != null && snapshot.annualRating() == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
        boolean hasInnovation = snapshot != null && snapshot.hasApprovedInnovation();
        metrics.put("isExcellent", isExcellent);
        metrics.put("hasApprovedInnovation", hasInnovation);

        if (rules.requireApprovedInnovationForCstdcs()) {
            if (!hasInnovation) {
                failedReasons.add("Chưa có sáng kiến kinh nghiệm hoặc đề tài NCKH được Hội đồng cấp trường công nhận đạt");
            }
        } else {
            if (!hasInnovation && !isExcellent) {
                failedReasons.add("Chưa có sáng kiến kinh nghiệm hoặc đề tài NCKH được Hội đồng cấp trường công nhận và chưa đạt mức Hoàn thành xuất sắc nhiệm vụ");
            }
        }

        if (failedReasons.isEmpty()) {
            return EligibilityResult.success(AwardTitle.TITLE_CSTDCS, metrics);
        }
        return EligibilityResult.failure(AwardTitle.TITLE_CSTDCS, failedReasons, metrics);
    }

    /**
     * Tính toán chỉ tiêu trần (Quota) số lượng Chiến sĩ thi đua cơ sở của đơn vị.
     * <p>
     * Công thức Integer Math theo CV 882: Quota = (count_ldtt * ceiling_percent) / 100
     * Làm tròn xuống (floor), không làm tròn lên.
     */
    public static int calculateUnitCstdcsCeiling(int ldttCount, RuleSetConfigSnapshot rules) {
        if (rules == null) {
            rules = RuleSetConfigSnapshot.defaultCv882();
        }
        if (ldttCount <= 0) {
            return 0;
        }
        return (ldttCount * rules.unitCeilingPercentage()) / 100;
    }

    /**
     * Thẩm định danh hiệu Tập thể Lao động tiên tiến.
     */
    public static EligibilityResult evaluateUnitLdtt(UnitEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        List<String> failedReasons = new ArrayList<>();
        Map<String, Object> metrics = new HashMap<>();

        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_TT, List.of("Dữ liệu đánh giá đơn vị trống (null)"), Map.of());
        }
        if (rules == null) {
            rules = RuleSetConfigSnapshot.defaultCv882();
        }

        metrics.put("totalStaffCount", snapshot.totalStaffCount());
        metrics.put("completedTaskStaffCount", snapshot.completedTaskStaffCount());
        metrics.put("ldttStaffCount", snapshot.ldttStaffCount());

        if (snapshot.totalStaffCount() <= 0) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_TT, List.of("Đơn vị không có nhân sự nào"), metrics);
        }

        // 1. 100% cá nhân hoàn thành nhiệm vụ trở lên
        if (snapshot.completedTaskStaffCount() < snapshot.totalStaffCount()) {
            int notCompleted = snapshot.totalStaffCount() - snapshot.completedTaskStaffCount();
            failedReasons.add("Có " + notCompleted + " cá nhân trong đơn vị không hoàn thành nhiệm vụ (yêu cầu 100% hoàn thành nhiệm vụ)");
        }

        // 2. Tối thiểu 70% cá nhân đạt danh hiệu Lao động tiên tiến
        double ldttPercent = (snapshot.ldttStaffCount() * 100.0) / snapshot.totalStaffCount();
        metrics.put("ldttPercentage", ldttPercent);
        if (ldttPercent < rules.collectiveLdttMinLdttStaffPercent()) {
            failedReasons.add("Tỷ lệ Lao động tiên tiến không đạt " + rules.collectiveLdttMinLdttStaffPercent() + "% (đạt " + String.format("%.1f", ldttPercent) + "%)");
        }

        // 3. Không có cá nhân bị kỷ luật từ Cảnh cáo trở lên
        DisciplineSeverity discipline = snapshot.maxStaffDisciplineSeverity() != null ? snapshot.maxStaffDisciplineSeverity() : DisciplineSeverity.NONE;
        metrics.put("maxStaffDisciplineSeverity", discipline.name());
        if (discipline.isWorseThanOrEqualTo(DisciplineSeverity.WARNING)) {
            failedReasons.add("Đơn vị có cá nhân bị xử lý kỷ luật từ hình thức Cảnh cáo trở lên (" + discipline.name() + ")");
        }

        if (failedReasons.isEmpty()) {
            return EligibilityResult.success(AwardTitle.TITLE_LDTT_TT, metrics);
        }
        return EligibilityResult.failure(AwardTitle.TITLE_LDTT_TT, failedReasons, metrics);
    }

    /**
     * Thẩm định danh hiệu Tập thể Lao động xuất sắc.
     */
    public static EligibilityResult evaluateUnitLdxs(UnitEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        List<String> failedReasons = new ArrayList<>();
        Map<String, Object> metrics = new HashMap<>();

        if (rules == null) {
            rules = RuleSetConfigSnapshot.defaultCv882();
        }

        // 1. Bắt buộc phải đạt Tập thể Lao động tiên tiến
        EligibilityResult ldttResult = evaluateUnitLdtt(snapshot, rules);
        metrics.putAll(ldttResult.metrics());
        metrics.put("collectiveLdttEligible", ldttResult.eligible());

        if (!ldttResult.eligible()) {
            failedReasons.add("Không đạt danh hiệu nền: Tập thể Lao động tiên tiến (" + String.join("; ", ldttResult.failedReasons()) + ")");
        }

        // 2. Bắt buộc có ít nhất 1 cá nhân đạt Chiến sĩ thi đua cơ sở
        int cstdcsCount = snapshot != null ? snapshot.cstdcsStaffCount() : 0;
        metrics.put("cstdcsStaffCount", cstdcsCount);
        if (cstdcsCount < rules.collectiveLdxsMinCstdcsCount()) {
            failedReasons.add("Đơn vị không có cá nhân đạt danh hiệu Chiến sĩ thi đua cơ sở (yêu cầu tối thiểu " + rules.collectiveLdxsMinCstdcsCount() + " cá nhân)");
        }

        // 3. Không có cá nhân bị kỷ luật từ Khiển trách trở lên
        DisciplineSeverity discipline = snapshot != null && snapshot.maxStaffDisciplineSeverity() != null ? snapshot.maxStaffDisciplineSeverity() : DisciplineSeverity.NONE;
        if (discipline.isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND)) {
            failedReasons.add("Đơn vị có cá nhân bị xử lý kỷ luật từ hình thức Khiển trách trở lên (" + discipline.name() + ")");
        }

        if (failedReasons.isEmpty()) {
            return EligibilityResult.success(AwardTitle.TITLE_LDXS_TT, metrics);
        }
        return EligibilityResult.failure(AwardTitle.TITLE_LDXS_TT, failedReasons, metrics);
    }
}

