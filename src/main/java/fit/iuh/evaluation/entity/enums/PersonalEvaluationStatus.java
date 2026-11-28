package fit.iuh.evaluation.entity.enums;

public enum PersonalEvaluationStatus {
    DRAFT,
    SUBMITTED,
    /** Trưởng đơn vị đã duyệt: hồ sơ vào danh sách bình xét thi đua cá nhân của đơn vị. */
    UNIT_APPROVED,
    UNIT_REVIEWED,
    FINAL_APPROVED,
    RETURNED;

    /** Hồ sơ đã được đơn vị duyệt (hoặc đã qua các bước sau đó) — được đưa vào danh sách bình xét. */
    public boolean isApprovedForEmulation() {
        return this == UNIT_APPROVED || this == UNIT_REVIEWED || this == FINAL_APPROVED;
    }

    /** Hồ sơ đã nộp, đang chờ đơn vị duyệt. */
    public boolean isAwaitingApproval() {
        return this == SUBMITTED;
    }
}
