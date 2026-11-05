package fit.iuh.evaluation.seniority.dto;

import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SeniorityCalculationResultDto {
    private String userId;
    private String personalId;
    private String fullName;
    private String departmentName;
    private String calculationDate;
    
    // Interval Union metrics
    private long totalWorkingDays;
    private long totalDeductedDays;
    private long netServiceDays;

    private int years;
    private int months;
    private int days;
    private int roundedYears; // Làm tròn 6 tháng thành 1 năm theo quy chế

    private boolean isHazardousJob;
    private String hazardousJobNote;

    // Kỷ niệm chương Ngành Công Thương: Thường 15 năm, độc hại 10 năm
    private boolean eligibleKyNiemChuongCongThuong;
    private int requiredYearsCongThuong;
    private String noteKyNiemChuongCongThuong;

    // Kỷ niệm chương Vì sự nghiệp Giáo dục: Thường 20 năm, độc hại 15 năm
    private boolean eligibleKyNiemChuongGiaoDuc;
    private int requiredYearsGiaoDuc;
    private String noteKyNiemChuongGiaoDuc;

    private List<String> activeIntervals;
    private List<String> deductedIntervals;
}
