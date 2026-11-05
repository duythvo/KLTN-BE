package fit.iuh.evaluation.seniority.util;

import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.entity.ServicePeriod;
import fit.iuh.evaluation.seniority.entity.enums.ServicePeriodType;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Thuật toán Hợp khoảng thời gian (Interval Union Algorithm) để tính Thâm niên công tác thực tế.
 * Theo công thức:
 * Thâm niên thực tế = Union(WORKING intervals) - Union(UNPAID_LEAVE U DISCIPLINARY_SUSPENSION)
 * Hỗ trợ:
 * - Khử trùng lặp khoảng thời gian chồng lấn
 * - Trừ chính xác ngày nghỉ không lương / kỷ luật
 * - Quy tắc làm tròn: >= 6 tháng tính thành 1 năm thâm niên
 * - Quy tắc ngành nghề nặng nhọc độc hại: Giảm 5 năm ngưỡng xét Kỷ niệm chương
 */
public class SeniorityCalculationHelper {

    public static class DateInterval {
        LocalDate start;
        LocalDate end;

        public DateInterval(LocalDate start, LocalDate end) {
            this.start = start;
            this.end = end;
        }

        public long getDays() {
            if (start.isAfter(end)) return 0;
            return ChronoUnit.DAYS.between(start, end) + 1;
        }

        @Override
        public String toString() {
            return String.format("[%s -> %s] (%d ngày)", start, end, getDays());
        }
    }

    /**
     * Thuật toán Interval Union: Gộp các khoảng thời gian bị chồng lấn hoặc liên tiếp nhau
     */
    public static List<DateInterval> unionIntervals(List<DateInterval> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return Collections.emptyList();
        }

        // Lọc các khoảng hợp lệ và sắp xếp theo ngày bắt đầu tăng dần
        List<DateInterval> valid = intervals.stream()
                .filter(i -> i.start != null && i.end != null && !i.start.isAfter(i.end))
                .sorted(Comparator.comparing(i -> i.start))
                .toList();

        if (valid.isEmpty()) return Collections.emptyList();

        List<DateInterval> merged = new ArrayList<>();
        DateInterval current = new DateInterval(valid.get(0).start, valid.get(0).end);

        for (int i = 1; i < valid.size(); i++) {
            DateInterval next = valid.get(i);
            // Nếu giao nhau hoặc nối tiếp nhau (current.end + 1 ngày >= next.start)
            if (!current.end.plusDays(1).isBefore(next.start)) {
                if (next.end.isAfter(current.end)) {
                    current.end = next.end;
                }
            } else {
                merged.add(current);
                current = new DateInterval(next.start, next.end);
            }
        }
        merged.add(current);
        return merged;
    }

    /**
     * Tính tổng số ngày giao nhau giữa 2 tập khoảng thời gian
     */
    public static long calculateIntersectionDays(List<DateInterval> activeList, List<DateInterval> deductedList) {
        long totalOverlap = 0;
        for (DateInterval d : deductedList) {
            for (DateInterval a : activeList) {
                LocalDate overlapStart = d.start.isAfter(a.start) ? d.start : a.start;
                LocalDate overlapEnd = d.end.isBefore(a.end) ? d.end : a.end;

                if (!overlapStart.isAfter(overlapEnd)) {
                    totalOverlap += ChronoUnit.DAYS.between(overlapStart, overlapEnd) + 1;
                }
            }
        }
        return totalOverlap;
    }

    /**
     * Hàm chính tính toán thâm niên thực tế từ danh sách các giai đoạn công tác
     */
    public static SeniorityCalculationResultDto calculateSeniority(
            String userId,
            String personalId,
            String fullName,
            String departmentName,
            boolean isHazardousUser,
            List<ServicePeriod> periods,
            LocalDate calculationDate
    ) {
        if (calculationDate == null) {
            calculationDate = LocalDate.now();
        }

        List<DateInterval> rawWorking = new ArrayList<>();
        List<DateInterval> rawDeducted = new ArrayList<>();
        boolean hasHazardousPeriod = false;

        if (periods != null) {
            for (ServicePeriod p : periods) {
                LocalDate start = p.getStartDate();
                LocalDate end = p.getEndDate() != null ? p.getEndDate() : calculationDate;

                if (end.isAfter(calculationDate)) {
                    end = calculationDate;
                }
                if (start == null || start.isAfter(end)) continue;

                if (Boolean.TRUE.equals(p.getIsHazardous())) {
                    hasHazardousPeriod = true;
                }

                if (p.getPeriodType() == ServicePeriodType.UNPAID_LEAVE ||
                    p.getPeriodType() == ServicePeriodType.DISCIPLINARY_SUSPENSION) {
                    rawDeducted.add(new DateInterval(start, end));
                } else {
                    rawWorking.add(new DateInterval(start, end));
                }
            }
        }

        // Hợp các khoảng làm việc và các khoảng giảm trừ
        List<DateInterval> mergedWorking = unionIntervals(rawWorking);
        List<DateInterval> mergedDeducted = unionIntervals(rawDeducted);

        long totalWorkingDays = mergedWorking.stream().mapToLong(DateInterval::getDays).sum();
        long totalDeductedDays = calculateIntersectionDays(mergedWorking, mergedDeducted);
        long netDays = Math.max(0, totalWorkingDays - totalDeductedDays);

        // Quy đổi ra Năm, Tháng, Ngày
        LocalDate baseDate = LocalDate.of(2000, 1, 1);
        LocalDate targetDate = baseDate.plusDays(netDays);
        Period period = Period.between(baseDate, targetDate);

        int years = period.getYears();
        int months = period.getMonths();
        int days = period.getDays();

        // Quy tắc làm tròn: Đủ 6 tháng trở lên được tính tròn thành 1 năm thâm niên
        int roundedYears = (months >= 6) ? (years + 1) : years;

        // Quy tắc độc hại: Nếu user có cờ độc hại hoặc có thời gian làm việc độc hại
        boolean isHazardousEffective = isHazardousUser || hasHazardousPeriod;
        int reqCongThuong = isHazardousEffective ? 10 : 15;
        int reqGiaoDuc = isHazardousEffective ? 15 : 20;

        boolean eligibleCongThuong = roundedYears >= reqCongThuong;
        boolean eligibleGiaoDuc = roundedYears >= reqGiaoDuc;

        List<String> activeIntervalStrs = mergedWorking.stream().map(DateInterval::toString).toList();
        List<String> deductedIntervalStrs = mergedDeducted.stream().map(DateInterval::toString).toList();

        return SeniorityCalculationResultDto.builder()
                .userId(userId)
                .personalId(personalId)
                .fullName(fullName)
                .departmentName(departmentName)
                .calculationDate(calculationDate != null ? calculationDate.toString() : LocalDate.now().toString())
                .totalWorkingDays(totalWorkingDays)
                .totalDeductedDays(totalDeductedDays)
                .netServiceDays(netDays)
                .years(years)
                .months(months)
                .days(days)
                .roundedYears(roundedYears)
                .isHazardousJob(isHazardousEffective)
                .hazardousJobNote(isHazardousEffective
                        ? "Áp dụng giảm 5 năm thâm niên do thuộc danh mục nghề nặng nhọc, độc hại (Điều 10 CV 882)"
                        : "Áp dụng thâm niên chuẩn đối với điều kiện lao động bình thường")
                .eligibleKyNiemChuongCongThuong(eligibleCongThuong)
                .requiredYearsCongThuong(reqCongThuong)
                .noteKyNiemChuongCongThuong(eligibleCongThuong
                        ? String.format("ĐỦ ĐIỀU KIỆN (Thâm niên %d năm >= ngưỡng %d năm)", roundedYears, reqCongThuong)
                        : String.format("CHƯA ĐỦ ĐIỀU KIỆN (Thâm niên %d năm < ngưỡng %d năm, còn thiếu %d năm)", roundedYears, reqCongThuong, reqCongThuong - roundedYears))
                .eligibleKyNiemChuongGiaoDuc(eligibleGiaoDuc)
                .requiredYearsGiaoDuc(reqGiaoDuc)
                .noteKyNiemChuongGiaoDuc(eligibleGiaoDuc
                        ? String.format("ĐỦ ĐIỀU KIỆN (Thâm niên %d năm >= ngưỡng %d năm)", roundedYears, reqGiaoDuc)
                        : String.format("CHƯA ĐỦ ĐIỀU KIỆN (Thâm niên %d năm < ngưỡng %d năm, còn thiếu %d năm)", roundedYears, reqGiaoDuc, reqGiaoDuc - roundedYears))
                .activeIntervals(activeIntervalStrs)
                .deductedIntervals(deductedIntervalStrs)
                .build();
    }
}
