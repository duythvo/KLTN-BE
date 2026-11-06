package fit.iuh.evaluation.seniority.dto;

import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdvancedAwardCheckResultDto {
    private String userId;
    private String personalId;
    private String fullName;
    private String departmentName;
    private String targetAcademicYear;

    // 1. Chiến sĩ thi đua Bộ Công Thương (Mẫu 07)
    // Điều kiện: 3 năm liên tục CSTĐCS + Có sáng kiến cấp Bộ/Tỉnh hoặc Đề tài cấp Bộ hoặc bài báo Q1/Q2
    private boolean eligibleCsttBoCongThuong;
    private String csttBoReason;
    private List<String> consecutiveCstdcsYears;
    private boolean hasMinistryLevelInitiative;

    // 2. Bằng khen Bộ Công Thương (Mẫu 09)
    // Điều kiện: 2 năm liên tục HTXSNV (hoặc 2 năm liên tục CSTĐCS)
    private boolean eligibleBangKhenBo;
    private String bangKhenBoReason;
    private List<String> consecutiveHtxsnvYears;

    // 3. Bằng khen Thủ tướng Chính phủ (Mẫu 11)
    // Điều kiện: 5 năm liên tục HTTNV trở lên + có ít nhất 3 lần đạt CSTĐCS
    private boolean eligibleBangKhenThuTuong;
    private String bangKhenThuTuongReason;
    private int consecutiveGoodYearsCount;
    private int cstdcsCountInPeriod;

    // 4. Chiến sĩ thi đua toàn quốc (Mẫu 08)
    // Điều kiện: 2 lần liên tục đạt CSTĐ cấp Bộ
    private boolean eligibleCstdToanQuoc;
    private String cstdToanQuocReason;

    // 5. Thâm niên Kỷ niệm chương (Mẫu 13 & Mẫu 15)
    private SeniorityCalculationResultDto seniorityResult;
}

