package fit.iuh.evaluation.engine.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;

/**
 * Snapshot cấu hình bộ quy tắc (RuleSet) cho một năm học/kỳ đánh giá cụ thể.
 * Được ánh xạ từ JSON trong bảng ees_rule_sets.parameters.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RuleSetConfigSnapshot(
        // Tiêu chí cá nhân LĐTT
        @JsonProperty("minMonthsANormal") int minMonthsANormal,
        @JsonProperty("maxMonthsBNormal") int maxMonthsBNormal,
        @JsonProperty("allowAnyMonthCOrD") boolean allowAnyMonthCOrD,
        @JsonProperty("requireTeachingQuotaMet") boolean requireTeachingQuotaMet,
        @JsonProperty("requireNckhQuotaMet") boolean requireNckhQuotaMet,
        @JsonProperty("maxAllowedDisciplinePersonalLdtt") DisciplineSeverity maxAllowedDisciplinePersonalLdtt,

        // Tiêu chí CSTĐCS
        @JsonProperty("unitCeilingPercentage") int unitCeilingPercentage,
        @JsonProperty("universityCeilingPercentage") int universityCeilingPercentage,
        @JsonProperty("minLdttForOneCstdcs") int minLdttForOneCstdcs,
        /**
         * KHÔNG CÒN DÙNG — giữ lại để đọc được parameters_json cũ.
         * CV 882 tr.5: CSTĐCS yêu cầu "Hoàn thành xuất sắc nhiệm vụ HOẶC có sáng kiến…", engine luôn áp dụng nhánh HOẶC.
         */
        @Deprecated
        @JsonProperty("requireApprovedInnovationForCstdcs") boolean requireApprovedInnovationForCstdcs,

        // Tiêu chí Tập thể LĐTT & LĐXS
        @JsonProperty("collectiveMinCompletedStaffPercent") double collectiveMinCompletedStaffPercent,
        @JsonProperty("collectiveLdttMinLdttStaffPercent") double collectiveLdttMinLdttStaffPercent,
        @JsonProperty("maxAllowedDisciplineCollectiveLdtt") DisciplineSeverity maxAllowedDisciplineCollectiveLdtt,
        @JsonProperty("collectiveLdxsMinLdttStaffPercent") double collectiveLdxsMinLdttStaffPercent,
        @JsonProperty("collectiveLdxsMinCstdcsCount") int collectiveLdxsMinCstdcsCount,
        @JsonProperty("maxAllowedDisciplineCollectiveLdxs") DisciplineSeverity maxAllowedDisciplineCollectiveLdxs
) {
    /**
     * Cấu hình mặc định chuẩn theo Công văn 882/ĐHCN-TCHC.
     */
    public static RuleSetConfigSnapshot defaultCv882() {
        return new RuleSetConfigSnapshot(
                11,                     // CV 882 tr.4: ít nhất 11 tháng loại A
                1,                      // max 1 tháng B
                false,                  // CV 882 tr.4: không có tháng nào bị xếp loại C hoặc D
                true,                   // giờ giảng (dữ liệu chưa tích hợp, service luôn truyền true)
                true,                   // CV 882 tr.6: định mức NCKH (dữ liệu chưa tích hợp, service luôn truyền true)
                DisciplineSeverity.NONE,// CV 882 tr.5: không bị kỷ luật từ khiển trách trở lên

                15,                     // CV 882 tr.5: trần 15% CSTĐCS đơn vị
                20,                     // CV 882 tr.6: trần 20% CSTĐCS toàn trường
                7,                      // < 7 LĐTT thì trần = 0
                false,                  // không còn dùng (xem requireApprovedInnovationForCstdcs)

                100.0,                  // CV 882 tr.3: LĐXS tập thể yêu cầu 100% cá nhân hoàn thành nhiệm vụ
                70.0,                   // CV 882 tr.2: >= 70% đạt LĐTT
                DisciplineSeverity.REPRIMAND, // CV 882 tr.2: tối đa Khiển trách (loại nếu Cảnh cáo trở lên)
                70.0,                   // CV 882 tr.3: >= 70% đạt LĐTT cho LĐXS
                1,                      // CV 882 tr.3: có cá nhân đạt CSTĐCS
                DisciplineSeverity.REPRIMAND // CV 882 tr.3–4: tối đa Khiển trách (loại nếu Cảnh cáo trở lên)
        );
    }
}

