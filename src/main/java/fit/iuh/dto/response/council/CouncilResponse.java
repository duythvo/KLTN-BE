package fit.iuh.dto.response.council;

import fit.iuh.entity.enums.CouncilStatus;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;

import java.util.Date;
import java.util.List;

public record CouncilResponse(
        String id,
        String code,
        String name,
        Date finishAt,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        CouncilStatus status,
        String departmentId,
        String departmentName,
        String roundId,
        String roundName,
        String createdBy,
        String updatedBy,
        List<CouncilMemberResponse> members,
        int assignedInnovationsCount,
        Date createdAt
) {
}