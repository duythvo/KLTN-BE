package fit.iuh.evaluation.event;

/** Phát ra (sau khi commit) khi lãnh đạo đơn vị trả hồ sơ tự đánh giá về cho cán bộ sửa lại. */
public record DossierReturnedEvent(String evaluationId, String periodId, String userId, String reason) {
}
