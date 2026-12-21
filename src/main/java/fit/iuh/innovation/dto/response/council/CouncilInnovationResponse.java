package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import java.util.Date;

/**
 * Một sáng kiến trong hội đồng: trạng thái, tiến độ chấm, phiếu của người xem và cảnh báo tác giả.
 */
public record CouncilInnovationResponse(
        String id,
        String innovationId,
        String innovationName,
        InnovationStatus status,
        String authorName,
        String departmentName,
        Date assignedAt,
        String assignedBy,
        Double averageScore,
        Long scoreCount,
        Integer eligibleMemberCount,
        Boolean canScore,
        String ownScoreId,
        Boolean isScore,
        Integer coAuthorCount,
        SchoolVoteSummary schoolVote,
        /**
         * Số phiếu lệch đang chờ người quản lý hội đồng xử lý (đánh dấu lệch / đã yêu cầu chấm
         * lại).
         */
        Integer pendingDeviations,
        /**
         * Trạng thái lệch của phiếu của chính người xem (RESCORE_REQUESTED = được yêu cầu chấm lại)
         * và lý do.
         */
        String ownDeviationStatus,
        String ownRescoreReason,
        /** Người xem là tác giả / đồng tác giả: chỉ cảnh báo, vẫn chấm được. */
        Boolean viewerIsAuthor,
        /** Số thành viên hội đồng là tác giả / đồng tác giả của bài (cảnh báo xung đột lợi ích). */
        Integer authorMembers,
        /**
         * Id người dùng của tác giả + đồng tác giả — để cảnh báo khi chuyển bài sang hội đồng có
         * tác giả (không chặn).
         */
        java.util.List<String> authorUserIds) {
    public CouncilInnovationResponse(
            String id,
            String innovationId,
            String innovationName,
            InnovationStatus status,
            String authorName,
            String departmentName,
            Date assignedAt,
            String assignedBy,
            Double averageScore,
            Long scoreCount,
            Integer eligibleMemberCount,
            Boolean canScore,
            String ownScoreId,
            Boolean isScore,
            Integer coAuthorCount,
            SchoolVoteSummary schoolVote,
            Integer pendingDeviations,
            String ownDeviationStatus,
            String ownRescoreReason,
            Boolean viewerIsAuthor,
            Integer authorMembers) {
        this(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                averageScore,
                scoreCount,
                eligibleMemberCount,
                canScore,
                ownScoreId,
                isScore,
                coAuthorCount,
                schoolVote,
                pendingDeviations,
                ownDeviationStatus,
                ownRescoreReason,
                viewerIsAuthor,
                authorMembers,
                null);
    }

    public CouncilInnovationResponse(
            String id,
            String innovationId,
            String innovationName,
            InnovationStatus status,
            String authorName,
            String departmentName,
            Date assignedAt,
            String assignedBy,
            Double averageScore,
            Long scoreCount,
            Integer eligibleMemberCount,
            Boolean canScore,
            String ownScoreId,
            Boolean isScore,
            Integer coAuthorCount,
            SchoolVoteSummary schoolVote,
            Integer pendingDeviations,
            String ownDeviationStatus,
            String ownRescoreReason) {
        this(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                averageScore,
                scoreCount,
                eligibleMemberCount,
                canScore,
                ownScoreId,
                isScore,
                coAuthorCount,
                schoolVote,
                pendingDeviations,
                ownDeviationStatus,
                ownRescoreReason,
                null,
                null,
                null);
    }

    public CouncilInnovationResponse(
            String id,
            String innovationId,
            String innovationName,
            InnovationStatus status,
            String authorName,
            String departmentName,
            Date assignedAt,
            String assignedBy,
            Double averageScore,
            Long scoreCount,
            Integer eligibleMemberCount,
            Boolean canScore,
            String ownScoreId,
            Boolean isScore,
            Integer coAuthorCount) {
        this(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                averageScore,
                scoreCount,
                eligibleMemberCount,
                canScore,
                ownScoreId,
                isScore,
                coAuthorCount,
                null,
                null,
                null,
                null);
    }

    public CouncilInnovationResponse withSchoolVote(SchoolVoteSummary vote) {
        return new CouncilInnovationResponse(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                null,
                (long) (vote.yes() + vote.no()),
                vote.eligibleCount(),
                vote.canVote(),
                null,
                isScore,
                coAuthorCount,
                vote,
                null,
                null,
                null,
                viewerIsAuthor,
                authorMembers,
                authorUserIds);
    }

    public CouncilInnovationResponse(
            String id,
            String innovationId,
            String innovationName,
            InnovationStatus status,
            String authorName,
            String departmentName,
            Date assignedAt,
            String assignedBy,
            Double averageScore,
            Long scoreCount,
            Integer eligibleMemberCount,
            Boolean canScore,
            String ownScoreId) {
        this(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                averageScore,
                scoreCount,
                eligibleMemberCount,
                canScore,
                ownScoreId,
                null,
                null);
    }

    public CouncilInnovationResponse(
            String id,
            String innovationId,
            String innovationName,
            InnovationStatus status,
            String authorName,
            String departmentName,
            Date assignedAt,
            String assignedBy,
            Double averageScore,
            Long scoreCount) {
        this(
                id,
                innovationId,
                innovationName,
                status,
                authorName,
                departmentName,
                assignedAt,
                assignedBy,
                averageScore,
                scoreCount,
                null,
                null,
                null,
                null,
                null);
    }
}
