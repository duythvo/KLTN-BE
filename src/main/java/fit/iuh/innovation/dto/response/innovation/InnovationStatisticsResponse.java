package fit.iuh.innovation.dto.response.innovation;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldDefaults;

/** Thống kê sáng kiến toàn hệ thống: theo trạng thái, theo nhóm kết quả và theo tháng. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = lombok.AccessLevel.PRIVATE)
public class InnovationStatisticsResponse {
    long totalInnovations;
    long approved;
    long pending;
    long rejected;
    List<MonthlyCount> newPerMonth;
    List<StatusRatio> byStatus;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = lombok.AccessLevel.PRIVATE)
    public static class MonthlyCount {
        String month;
        long count;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = lombok.AccessLevel.PRIVATE)
    public static class StatusRatio {
        String status;
        long count;
        double percentage;
    }
}
