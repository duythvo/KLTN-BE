package fit.iuh.innovation.dto.response.council;
import fit.iuh.shared.entity.Role;

import fit.iuh.innovation.entity.enums.CouncilRole;

public record CouncilMemberResponse(
        String id,
        String userId,
        String personalId,
        String fullName,
        String email,
        CouncilRole role,
        String departmentName
) {
}