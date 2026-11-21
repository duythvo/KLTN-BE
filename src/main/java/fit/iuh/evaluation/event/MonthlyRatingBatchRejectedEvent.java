package fit.iuh.evaluation.event;

/** Phát ra (sau khi commit) khi Phòng TC-HC trả lại lô điểm tháng do Thư ký Khoa nạp. */
public record MonthlyRatingBatchRejectedEvent(String batchId, String periodId, String departmentId,
                                              String submittedByPersonalId, String reason) {
}
