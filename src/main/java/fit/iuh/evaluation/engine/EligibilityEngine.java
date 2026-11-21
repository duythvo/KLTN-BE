package fit.iuh.evaluation.engine;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.dto.UnitEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.CstdcsBasis;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Động cơ Quy tắc Thẩm định Điều kiện Thi đua (Eligibility Engine).
 * <p>
 * Thiết kế: Pure Function (Hàm thuần) theo ADR-006.
 * - Không phụ thuộc Spring ApplicationContext
 * - Không gọi Database hay Service bên ngoài (Zero side-effects)
 * - Nhận dữ liệu bất biến (Snapshots) -> Trả về kết quả xác định (Deterministic output)
 * <p>
 * Căn cứ: Công văn 882/ĐHCN-TCHC ngày 25/6/2025 (docs/phases/PHASE-09, mục 1 trích nguyên văn).
 * Các ngưỡng mang tính pháp lý (6 tháng, khiển trách, cảnh cáo, thai sản) được cố định theo văn bản;
 * các ngưỡng số (11 tháng A, 70%, 100%, số CSTĐCS tối thiểu) đọc từ RuleSetConfigSnapshot.
 */
public final class EligibilityEngine {

    /** CV 882 tr.5: không bình xét LĐTT với cá nhân mới tuyển dụng có thời gian làm việc dưới 06 tháng. */
    static final int NEW_HIRE_MIN_WORKING_MONTHS = 6;

    /** CV 882 tr.5: thời gian nghỉ thai sản được tính để bình xét LĐTT (coi như tháng đạt). */
    static final Set<MonthlyRatingGrade> NEUTRAL_GRADES = Set.of(MonthlyRatingGrade.NGHI_THAI_SAN);

    /** CV 882 tr.5: CSTĐCS — không có tháng nào bị xếp từ loại B trở xuống. Nghỉ ốm / không xếp loại không được miễn trừ. */
    static final Set<MonthlyRatingGrade> BELOW_A_GRADES = Set.of(
            MonthlyRatingGrade.B, MonthlyRatingGrade.C, MonthlyRatingGrade.D,
            MonthlyRatingGrade.NGHI_OM, MonthlyRatingGrade.KHONG_XEP_LOAI);

    private EligibilityEngine() {
        // Pure utility class, không tạo instance
    }

    // =====================================================================
    // CÁ NHÂN
    // =====================================================================

    /**
     * Thẩm định danh hiệu Lao động tiên tiến (Cá nhân) — CV 882 tr.4–5.
     */
    public static EligibilityResult evaluatePersonalLdtt(PersonalEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_CN, List.of("Dữ liệu đánh giá cá nhân trống (null)"), Map.of());
        }
        rules = rulesOrDefault(rules);

        List<String> failed = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        Map<String, Object> metrics = new HashMap<>();
        MonthCounts months = MonthCounts.of(snapshot.monthlyRatings());
        months.putInto(metrics);

        // 1. Mức xếp loại năm: Hoàn thành tốt nhiệm vụ trở lên
        AnnualEvaluationRating rating = snapshot.annualRating();
        metrics.put("annualRating", rating != null ? rating.name() : "CHUA_DANH_GIA");
        if (rating == null) {
            pending.add("Chưa có mức xếp loại chất lượng năm học");
        } else if (!isGoodOrBetter(rating)) {
            failed.add("Mức xếp loại năm học dưới \"Hoàn thành tốt nhiệm vụ\" (CV 882 tr.4)");
        }

        // 2. Kỷ luật: không bình xét nếu bị kỷ luật từ khiển trách trở lên
        DisciplineSeverity discipline = disciplineOrNone(snapshot.maxDisciplineSeverity());
        metrics.put("maxDisciplineSeverity", discipline.name());
        if (discipline.isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND)) {
            failed.add("Bị kỷ luật từ hình thức khiển trách trở lên trong năm học (" + discipline.name() + ") (CV 882 tr.5)");
        }

        // 3. Mới tuyển dụng dưới 6 tháng
        int workingMonths = snapshot.workingMonths();
        metrics.put("workingMonths", workingMonths);
        metrics.put("newHire", snapshot.newHire());
        if (snapshot.newHire() && workingMonths < NEW_HIRE_MIN_WORKING_MONTHS) {
            failed.add("Mới tuyển dụng, thời gian làm việc dưới 06 tháng (" + workingMonths + " tháng) (CV 882 tr.5)");
        }

        // 4. Không có tháng C hoặc D
        if (!rules.allowAnyMonthCOrD() && months.countCOrD() > 0) {
            failed.add("Có " + months.countCOrD() + " tháng bị xếp loại C hoặc D (CV 882 tr.4)");
        }

        // 5. Ít nhất 11 tháng loại A (tháng nghỉ thai sản được tính)
        int required = rules.minMonthsANormal() > 0 ? rules.minMonthsANormal() : 11;
        int achieved = months.achieved();
        int missing = Math.max(0, snapshot.missingMonths());
        metrics.put("requiredMonthsA", required);
        metrics.put("achievedMonths", achieved);
        metrics.put("missingMonths", missing);
        if (achieved + missing < required) {
            String maternity = months.neutral() > 0 ? ", tính cả " + months.neutral() + " tháng nghỉ thai sản" : "";
            failed.add("Không đủ " + required + " tháng xếp loại A (đạt " + achieved + "/" + required + maternity
                    + (missing > 0 ? "; kể cả " + missing + " tháng chưa có kết quả cũng không đủ" : "") + ") (CV 882 tr.4)");
        } else if (achieved < required) {
            pending.add("Còn " + missing + " tháng chưa có kết quả bình xét (đã đạt " + achieved + "/" + required + " tháng loại A)");
        }

        // 6. Định mức chuyên môn giảng viên (CV 882 tr.6) — dữ liệu chưa tích hợp, service luôn truyền true
        if (snapshot.isFacultyMember()) {
            metrics.put("teachingQuotaMet", snapshot.teachingQuotaMet());
            metrics.put("nckhQuotaMet", snapshot.nckhQuotaMet());
            if (rules.requireTeachingQuotaMet() && !snapshot.teachingQuotaMet()) {
                failed.add("Chưa hoàn thành định mức giờ giảng dạy theo quy định");
            }
            if (rules.requireNckhQuotaMet() && !snapshot.nckhQuotaMet()) {
                failed.add("Giảng viên chưa hoàn thành nhiệm vụ nghiên cứu khoa học (NCKH) theo quy định (CV 882 tr.6)");
            }
        }

        return EligibilityResult.of(AwardTitle.TITLE_LDTT_CN, failed, pending, metrics, null);
    }

    /**
     * Thẩm định danh hiệu Chiến sĩ thi đua cơ sở (CSTĐCS) — CV 882 tr.5–6.
     */
    public static EligibilityResult evaluatePersonalCstdcs(PersonalEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        rules = rulesOrDefault(rules);
        EligibilityResult ldtt = evaluatePersonalLdtt(snapshot, rules);
        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_CSTDCS, ldtt.failedReasons(), Map.of());
        }

        List<String> failed = new ArrayList<>();
        Set<String> pending = new LinkedHashSet<>();
        Map<String, Object> metrics = new HashMap<>(ldtt.metrics());
        metrics.put("ldttStatus", ldtt.status().name());

        // 1. Đạt tiêu chuẩn danh hiệu Lao động tiên tiến
        if (ldtt.isIneligible()) {
            failed.add("Không đạt tiêu chuẩn Lao động tiên tiến: " + String.join("; ", ldtt.failedReasons()));
        } else {
            pending.addAll(ldtt.pendingReasons());
        }

        // 2. Cả năm học không có tháng nào bị xếp từ loại B trở xuống (tháng nghỉ thai sản không bị tính)
        MonthCounts months = MonthCounts.of(snapshot.monthlyRatings());
        if (months.belowA() > 0) {
            failed.add("Có " + months.belowA() + " tháng xếp loại dưới A (B, C, D, nghỉ ốm hoặc không xếp loại) (CV 882 tr.5)");
        } else if (snapshot.missingMonths() > 0) {
            pending.add("Còn " + snapshot.missingMonths() + " tháng chưa có kết quả bình xét (CSTĐCS yêu cầu tất cả các tháng đạt loại A)");
        }

        // 3. Hoàn thành xuất sắc nhiệm vụ HOẶC có sáng kiến được Hội đồng sáng kiến Nhà trường công nhận
        AnnualEvaluationRating rating = snapshot.annualRating();
        boolean excellent = rating == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
        boolean innovation = snapshot.hasApprovedInnovation();
        metrics.put("isExcellent", excellent);
        metrics.put("hasApprovedInnovation", innovation);

        CstdcsBasis basis = excellent ? CstdcsBasis.EXCELLENT : innovation ? CstdcsBasis.INNOVATION : null;
        if (basis == null && rating != null) {
            failed.add("Chưa \"Hoàn thành xuất sắc nhiệm vụ\" và chưa có sáng kiến được Hội đồng sáng kiến Nhà trường công nhận (CV 882 tr.5)");
        }
        metrics.put("basis", basis != null ? basis.name() : null);

        return EligibilityResult.of(AwardTitle.TITLE_CSTDCS, failed, new ArrayList<>(pending), metrics, basis);
    }

    // =====================================================================
    // TẬP THỂ
    // =====================================================================

    /**
     * Tính toán chỉ tiêu trần (Quota) số lượng Chiến sĩ thi đua cơ sở của đơn vị.
     * <p>
     * Công thức Integer Math theo CV 882: Quota = (count_ldtt * ceiling_percent) / 100
     * Làm tròn xuống (floor), không làm tròn lên.
     */
    public static int calculateUnitCstdcsCeiling(int ldttCount, RuleSetConfigSnapshot rules) {
        rules = rulesOrDefault(rules);
        if (ldttCount <= 0) {
            return 0;
        }
        return (ldttCount * rules.unitCeilingPercentage()) / 100;
    }

    /**
     * Thẩm định danh hiệu Tập thể Lao động tiên tiến — CV 882 tr.2 (Khoản 1 Điều 28 Luật TĐKT).
     */
    public static EligibilityResult evaluateUnitLdtt(UnitEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_TT, List.of("Dữ liệu đánh giá đơn vị trống (null)"), Map.of());
        }
        rules = rulesOrDefault(rules);

        List<String> failed = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        Map<String, Object> metrics = unitMetrics(snapshot);
        if (snapshot.totalStaffCount() <= 0) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDTT_TT, List.of("Đơn vị không có nhân sự nào"), metrics);
        }

        // a) Hoàn thành tốt nhiệm vụ được giao
        AnnualEvaluationRating rating = snapshot.unitRating();
        if (rating == null) {
            pending.add("Đơn vị chưa có mức xếp loại mức độ hoàn thành nhiệm vụ");
        } else if (!isGoodOrBetter(rating)) {
            failed.add("Đơn vị chưa đạt mức \"Hoàn thành tốt nhiệm vụ\" (CV 882 tr.2)");
        }

        // c) Ít nhất 70% cá nhân đạt LĐTT
        double minPercent = percentOrDefault(rules.collectiveLdttMinLdttStaffPercent(), 70.0);
        checkLdttPercentage(snapshot, minPercent, "CV 882 tr.2", metrics, failed);

        // c) Không có cá nhân bị kỷ luật từ hình thức cảnh cáo trở lên
        checkCollectiveDiscipline(snapshot, "CV 882 tr.2", failed);

        return EligibilityResult.of(AwardTitle.TITLE_LDTT_TT, failed, pending, metrics, null);
    }

    /**
     * Thẩm định danh hiệu Tập thể Lao động xuất sắc — CV 882 tr.3–4 (Khoản 1 Điều 27 Luật TĐKT).
     */
    public static EligibilityResult evaluateUnitLdxs(UnitEvaluationSnapshot snapshot, RuleSetConfigSnapshot rules) {
        if (snapshot == null) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDXS_TT, List.of("Dữ liệu đánh giá đơn vị trống (null)"), Map.of());
        }
        rules = rulesOrDefault(rules);

        List<String> failed = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        Map<String, Object> metrics = unitMetrics(snapshot);
        if (snapshot.totalStaffCount() <= 0) {
            return EligibilityResult.failure(AwardTitle.TITLE_LDXS_TT, List.of("Đơn vị không có nhân sự nào"), metrics);
        }

        // a) Hoàn thành xuất sắc nhiệm vụ
        AnnualEvaluationRating rating = snapshot.unitRating();
        if (rating == null) {
            pending.add("Đơn vị chưa có mức xếp loại mức độ hoàn thành nhiệm vụ");
        } else if (rating != AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU) {
            failed.add("Đơn vị chưa đạt mức \"Hoàn thành xuất sắc nhiệm vụ\" (CV 882 tr.3)");
        }

        // c) 100% cá nhân hoàn thành nhiệm vụ, trong đó ít nhất 70% đạt LĐTT
        double minCompleted = percentOrDefault(rules.collectiveMinCompletedStaffPercent(), 100.0);
        double completedPercent = snapshot.completedTaskStaffCount() * 100.0 / snapshot.totalStaffCount();
        metrics.put("completedPercentage", completedPercent);
        if (completedPercent < minCompleted) {
            int notCompleted = snapshot.totalStaffCount() - snapshot.completedTaskStaffCount();
            failed.add("Có " + notCompleted + " cá nhân chưa được xếp loại từ Hoàn thành nhiệm vụ trở lên (yêu cầu 100%) (CV 882 tr.3)");
        }
        double minPercent = percentOrDefault(rules.collectiveLdxsMinLdttStaffPercent(), 70.0);
        checkLdttPercentage(snapshot, minPercent, "CV 882 tr.3", metrics, failed);

        // d) Có cá nhân đạt danh hiệu Chiến sĩ thi đua cơ sở
        int minCstdcs = rules.collectiveLdxsMinCstdcsCount() > 0 ? rules.collectiveLdxsMinCstdcsCount() : 1;
        if (snapshot.cstdcsStaffCount() < minCstdcs) {
            failed.add("Đơn vị không có cá nhân đạt danh hiệu Chiến sĩ thi đua cơ sở (CV 882 tr.3)");
        }

        // Không có cá nhân bị kỷ luật từ hình thức cảnh cáo trở lên
        checkCollectiveDiscipline(snapshot, "CV 882 tr.3–4", failed);

        return EligibilityResult.of(AwardTitle.TITLE_LDXS_TT, failed, pending, metrics, null);
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    private static RuleSetConfigSnapshot rulesOrDefault(RuleSetConfigSnapshot rules) {
        return rules != null ? rules : RuleSetConfigSnapshot.defaultCv882();
    }

    private static DisciplineSeverity disciplineOrNone(DisciplineSeverity s) {
        return s != null ? s : DisciplineSeverity.NONE;
    }

    private static boolean isGoodOrBetter(AnnualEvaluationRating r) {
        return r == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU || r == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
    }

    /** Rule set cũ trong CSDL có thể thiếu trường (Jackson gán 0) — dùng giá trị CV 882 thay vì ngưỡng 0%. */
    private static double percentOrDefault(double value, double fallback) {
        return value > 0 ? value : fallback;
    }

    private static Map<String, Object> unitMetrics(UnitEvaluationSnapshot s) {
        Map<String, Object> metrics = new HashMap<>();
        metrics.put("unitRating", s.unitRating() != null ? s.unitRating().name() : "CHUA_DANH_GIA");
        metrics.put("totalStaffCount", s.totalStaffCount());
        metrics.put("completedTaskStaffCount", s.completedTaskStaffCount());
        metrics.put("ldttStaffCount", s.ldttStaffCount());
        metrics.put("cstdcsStaffCount", s.cstdcsStaffCount());
        metrics.put("maxStaffDisciplineSeverity", disciplineOrNone(s.maxStaffDisciplineSeverity()).name());
        return metrics;
    }

    private static void checkLdttPercentage(UnitEvaluationSnapshot s, double minPercent, String cite,
                                            Map<String, Object> metrics, List<String> failed) {
        double ldttPercent = s.ldttStaffCount() * 100.0 / s.totalStaffCount();
        metrics.put("ldttPercentage", ldttPercent);
        if (ldttPercent < minPercent) {
            failed.add("Tỷ lệ cá nhân đạt Lao động tiên tiến chưa đủ " + String.format("%.0f", minPercent) + "% (đạt "
                    + String.format("%.1f", ldttPercent) + "%, " + s.ldttStaffCount() + "/" + s.totalStaffCount() + ") (" + cite + ")");
        }
    }

    private static void checkCollectiveDiscipline(UnitEvaluationSnapshot s, String cite, List<String> failed) {
        DisciplineSeverity d = disciplineOrNone(s.maxStaffDisciplineSeverity());
        if (d.isWorseThanOrEqualTo(DisciplineSeverity.WARNING)) {
            failed.add("Đơn vị có cá nhân bị kỷ luật từ hình thức cảnh cáo trở lên (" + d.name() + ") (" + cite + ")");
        }
    }

    /** Thống kê kết quả bình xét các tháng đã có dữ liệu. */
    private record MonthCounts(long a, long b, long c, long d, long neutral, long belowA) {
        static MonthCounts of(List<MonthlyRatingGrade> grades) {
            List<MonthlyRatingGrade> g = grades != null ? grades : List.of();
            return new MonthCounts(
                    g.stream().filter(x -> x == MonthlyRatingGrade.A).count(),
                    g.stream().filter(x -> x == MonthlyRatingGrade.B).count(),
                    g.stream().filter(x -> x == MonthlyRatingGrade.C).count(),
                    g.stream().filter(x -> x == MonthlyRatingGrade.D).count(),
                    g.stream().filter(NEUTRAL_GRADES::contains).count(),
                    g.stream().filter(BELOW_A_GRADES::contains).count());
        }

        int achieved() {
            return (int) (a + neutral);
        }

        long countCOrD() {
            return c + d;
        }

        void putInto(Map<String, Object> metrics) {
            metrics.put("countMonthsA", a);
            metrics.put("countMonthsB", b);
            metrics.put("countMonthsC", c);
            metrics.put("countMonthsD", d);
            metrics.put("countMonthsMaternity", neutral);
        }
    }
}
