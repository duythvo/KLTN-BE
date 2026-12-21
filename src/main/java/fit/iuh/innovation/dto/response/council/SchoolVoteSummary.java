package fit.iuh.innovation.dto.response.council;

/** Tổng hợp biểu quyết cấp Trường của một sáng kiến và người xem có được bỏ phiếu không. */
public record SchoolVoteSummary(
        int eligibleCount,
        int yes,
        int no,
        int pending,
        int requiredYes,
        Boolean ownVote,
        boolean canVote,
        String status,
        String blockedReason) {}
