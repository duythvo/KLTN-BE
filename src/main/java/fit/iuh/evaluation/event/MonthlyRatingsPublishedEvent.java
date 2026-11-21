package fit.iuh.evaluation.event;

import java.util.Set;

/**
 * Phát ra (sau khi transaction commit) khi một lô điểm tháng được ban hành.
 * Module Thông báo (PHASE-09 Giai đoạn 4) lắng nghe để báo cho cán bộ có điểm trong lô.
 *
 * @param departmentId null nếu TC-HC nạp cho toàn trường
 */
public record MonthlyRatingsPublishedEvent(String batchId, String periodId, String departmentId, Set<String> userIds) {
}
