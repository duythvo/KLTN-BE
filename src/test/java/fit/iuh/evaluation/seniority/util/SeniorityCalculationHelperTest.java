package fit.iuh.evaluation.seniority.util;

import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.entity.ServicePeriod;
import fit.iuh.evaluation.seniority.entity.enums.ServicePeriodType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Kiểm thử Thuật toán Hợp khoảng thời gian (Interval Union) tính Thâm niên - Phase 7")
public class SeniorityCalculationHelperTest {

    @Test
    @DisplayName("TC-SEN-01: Gộp các khoảng thời gian làm việc bị chồng lấn (Overlapping intervals)")
    void testOverlappingIntervalsUnion() {
        // Khoảng 1: 01/01/2015 -> 31/12/2018 (4 năm)
        // Khoảng 2: 01/06/2017 -> 31/12/2020 (chồng lấn với khoảng 1)
        // Khi gộp lại phải thành 1 khoảng duy nhất: 01/01/2015 -> 31/12/2020 (6 năm = 2192 ngày)
        List<SeniorityCalculationHelper.DateInterval> intervals = List.of(
                new SeniorityCalculationHelper.DateInterval(LocalDate.of(2015, 1, 1), LocalDate.of(2018, 12, 31)),
                new SeniorityCalculationHelper.DateInterval(LocalDate.of(2017, 6, 1), LocalDate.of(2020, 12, 31))
        );

        List<SeniorityCalculationHelper.DateInterval> merged = SeniorityCalculationHelper.unionIntervals(intervals);

        assertEquals(1, merged.size(), "Hai khoảng chồng lấn phải được gộp thành 1 khoảng duy nhất");
        assertEquals(LocalDate.of(2015, 1, 1), merged.get(0).start);
        assertEquals(LocalDate.of(2020, 12, 31), merged.get(0).end);
    }

    @Test
    @DisplayName("TC-SEN-02: Trừ chính xác thời gian nghỉ không lương (UNPAID_LEAVE)")
    void testUnpaidLeaveDeduction() {
        // Làm việc: 01/01/2010 -> 31/12/2025 (16 năm)
        // Nghỉ không lương: 01/01/2018 -> 31/12/2018 (365 ngày)
        List<ServicePeriod> periods = List.of(
                ServicePeriod.builder()
                        .startDate(LocalDate.of(2010, 1, 1))
                        .endDate(LocalDate.of(2025, 12, 31))
                        .periodType(ServicePeriodType.WORKING)
                        .isHazardous(false)
                        .build(),
                ServicePeriod.builder()
                        .startDate(LocalDate.of(2018, 1, 1))
                        .endDate(LocalDate.of(2018, 12, 31))
                        .periodType(ServicePeriodType.UNPAID_LEAVE)
                        .isHazardous(false)
                        .build()
        );

        SeniorityCalculationResultDto result = SeniorityCalculationHelper.calculateSeniority(
                "u1", "01003001", "TS. Nguyễn Văn Giảng", "Khoa CNTT", false, periods, LocalDate.of(2025, 12, 31)
        );

        assertEquals(365, result.getTotalDeductedDays(), "Số ngày giảm trừ phải đúng 365 ngày");
        assertEquals(15, result.getYears(), "Sau khi trừ 1 năm nghỉ không lương, còn đúng 15 năm thâm niên");
        assertTrue(result.isEligibleKyNiemChuongCongThuong(), "Đủ 15 năm thâm niên phải đạt Kỷ niệm chương Công Thương");
    }

    @Test
    @DisplayName("TC-SEN-03: Giảm 5 năm ngưỡng thâm niên đối với công việc độc hại (is_hazardous == true)")
    void testHazardousSeniorityReduction() {
        // Cán bộ làm việc 11 năm trong môi trường độc hại (01/01/2014 -> 31/12/2024)
        List<ServicePeriod> periods = List.of(
                ServicePeriod.builder()
                        .startDate(LocalDate.of(2014, 1, 1))
                        .endDate(LocalDate.of(2024, 12, 31))
                        .periodType(ServicePeriodType.WORKING)
                        .isHazardous(true)
                        .build()
        );

        SeniorityCalculationResultDto result = SeniorityCalculationHelper.calculateSeniority(
                "u2", "01003002", "ThS. Độc Hại", "Khoa Công nghệ Hóa học", true, periods, LocalDate.of(2024, 12, 31)
        );

        assertTrue(result.isHazardousJob(), "Phải nhận diện là công việc độc hại");
        assertEquals(10, result.getRequiredYearsCongThuong(), "Ngưỡng KNC Công Thương phải giảm xuống 10 năm thay vì 15 năm");
        assertTrue(result.isEligibleKyNiemChuongCongThuong(), "Có 11 năm thâm niên độc hại >= 10 năm nên ĐỦ ĐIỀU KIỆN");
    }

    @Test
    @DisplayName("TC-SEN-04: Quy tắc làm tròn >= 6 tháng thành 1 năm thâm niên")
    void testRoundingRule() {
        // Làm việc: 14 năm 7 tháng (01/01/2010 -> 01/08/2024)
        List<ServicePeriod> periods = List.of(
                ServicePeriod.builder()
                        .startDate(LocalDate.of(2010, 1, 1))
                        .endDate(LocalDate.of(2024, 8, 1))
                        .periodType(ServicePeriodType.WORKING)
                        .isHazardous(false)
                        .build()
        );

        SeniorityCalculationResultDto result = SeniorityCalculationHelper.calculateSeniority(
                "u3", "01003003", "Cán bộ thâm niên", "Phòng TC-HC", false, periods, LocalDate.of(2024, 8, 1)
        );

        assertEquals(14, result.getYears());
        assertTrue(result.getMonths() >= 6, "Số tháng phải >= 6 tháng");
        assertEquals(15, result.getRoundedYears(), "14 năm 7 tháng được làm tròn thành 15 năm thâm niên");
        assertTrue(result.isEligibleKyNiemChuongCongThuong(), "Sau khi làm tròn đủ 15 năm -> ĐẠT KNC Công Thương");
    }
}

