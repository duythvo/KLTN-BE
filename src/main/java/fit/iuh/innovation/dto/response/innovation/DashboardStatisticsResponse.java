package fit.iuh.innovation.dto.response.innovation;

import java.util.List;

/** Số liệu trang Thống kê theo phạm vi xem. */
public record DashboardStatisticsResponse(
        long totalInnovations,
        long submitted,
        long approved,
        long waitingKhoa,
        long waitingTruong,
        long pending,
        long rejected,
        long trackingOnly,
        List<Stage> stages,
        List<Faculty> faculties,
        List<InnovationStatisticsResponse.StatusRatio> byStatus,
        List<InnovationStatisticsResponse.MonthlyCount> newPerMonth) {
    public record Stage(String key, String label, long count, List<String> statuses) {}

    public record Faculty(
            String id,
            String name,
            long passed,
            long rejected,
            long pending,
            boolean provisional) {}
}
