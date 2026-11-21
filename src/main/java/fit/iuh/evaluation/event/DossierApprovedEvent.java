package fit.iuh.evaluation.event;

import java.util.List;

/** Phát ra (sau khi commit) khi trưởng đơn vị duyệt hồ sơ tự đánh giá — hồ sơ vào danh sách bình xét thi đua. */
public record DossierApprovedEvent(String periodId, List<String> userIds) {
}
