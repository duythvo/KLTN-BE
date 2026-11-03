package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.DisciplineSeverity;

/**
 * Snapshot cấu hình bộ quy tắc (RuleSet) cho một năm học/kỳ đánh giá cụ thể.
 * Được ánh xạ từ JSON trong bảng ees_rule_sets.parameters.
 */
public record RuleSetConfigSnapshot(
        // Tiêu chí cá nhân LĐTT
        int minMonthsANormal,
        int maxMonthsBNormal,
        boolean allowAnyMonthCOrD,
        boolean requireTeachingQuotaMet,
        boolean requireNckhQuotaMet,
        DisciplineSeverity maxAllowedDisciplinePersonalLdtt,

        // Tiêu chí CSTĐCS
        int unitCeilingPercentage,
        int universityCeilingPercentage,
        int minLdttForOneCstdcs,
        boolean requireApprovedInnovationForCstdcs,

        // Tiêu chí Tập thể LĐTT & LĐXS
        double collectiveMinCompletedStaffPercent,
        double collectiveLdttMinLdttStaffPercent,
        DisciplineSeverity maxAllowedDisciplineCollectiveLdtt,
        double collectiveLdxsMinLdttStaffPercent,
        int collectiveLdxsMinCstdcsCount,
        DisciplineSeverity maxAllowedDisciplineCollectiveLdxs
) {
    /**
     * Cấu hình mặc định chuẩn theo Công văn 882/ĐHCN-TCHC.
     */
    public static RuleSetConfigSnapshot defaultCv882() {
        return new RuleSetConfigSnapshot(
                10,                     // min 10 tháng A
                2,                      // max 2 tháng B
                false,                  // không được có tháng C hoặc D
                true,                   // đạt giờ giảng
                true,                   // đạt giờ NCKH
                DisciplineSeverity.NONE,// không kỷ luật

                15,                     // trần 15% CSTĐCS đơn vị
                20,                     // trần 20% CSTĐCS toàn trường
                7,                      // < 7 LĐTT thì trần = 0
                true,                   // bắt buộc có sáng kiến/NCKH công nhận

                100.0,                  // 100% hoàn thành nhiệm vụ trở lên
                70.0,                   // >= 70% đạt LĐTT
                DisciplineSeverity.REPRIMAND, // LĐTT tập thể cho phép tối đa Khiển trách (loại nếu Cảnh cáo trở lên)
                70.0,                   // >= 70% đạt LĐTT cho LĐXS
                1,                      // tối thiểu 1 cá nhân CSTĐCS
                DisciplineSeverity.NONE // LĐXS tập thể không có cá nhân bị kỷ luật từ Khiển trách trở lên
        );
    }
}

