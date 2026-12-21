package fit.iuh.innovation.dto.response.council;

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
