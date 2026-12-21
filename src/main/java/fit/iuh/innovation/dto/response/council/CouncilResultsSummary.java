package fit.iuh.innovation.dto.response.council;

import java.util.List;

/**
 * Kết quả các hội đồng đã đóng của một cấp (/ đợt / khoa): số liệu từng hội đồng và bảng xếp hạng
 * sáng kiến theo điểm.
 */
public record CouncilResultsSummary(List<CouncilRow> councils, List<Item> items) {
    public record CouncilRow(
            String id,
            String name,
            String departmentName,
            int innovations,
            int passed,
            int failed,
            Double averageScore) {}

    /** passed: true = đạt cấp này, false = không đạt, null = chỉ theo dõi / chưa có kết quả. */
    public record Item(
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            String councilId,
            String councilName,
            Double averageScore,
            long scoreCount,
            String status,
            Boolean passed) {}

    /**
     * Dạng API: mọi dòng hội đồng (để tính tổng), sáng kiến điểm cao nhất và một trang của bảng xếp
     * hạng.
     */
    public record Paged(
            List<CouncilRow> councils,
            Item best,
            fit.iuh.shared.dto.response.PageResponse<Item> items) {}

    public Paged page(int page, int size) {
        Item best = items.stream().filter(i -> i.averageScore() != null).findFirst().orElse(null);
        return new Paged(
                councils, best, fit.iuh.shared.dto.response.PageResponse.slice(items, page, size));
    }
}
