package fit.iuh.evaluation.voting.entity.enums;

public enum VoteSessionStatus {
    CREATED,
    OPENED,
    CLOSED,
    PUBLISHED,
    /** Vòng họp đơn vị bị huỷ để làm lại (có lý do) hoặc hết giờ mà không đủ 2/3 phiếu. */
    CANCELLED
}

