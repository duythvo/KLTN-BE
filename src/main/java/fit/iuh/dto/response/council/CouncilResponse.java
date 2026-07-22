package fit.iuh.dto.response.council;

import fit.iuh.entity.enums.ReviewCouncilLevelEnum;

import java.util.Date;
import java.util.List;

public record CouncilResponse(
        String id,
        String name,
        Date finishAt,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        String departmentId,
        String departmentName,
        String createdBy,
        String updatedBy,
        List<CouncilMemberResponse> members
) {
}