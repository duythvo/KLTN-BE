package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.enums.CouncilRole;

/** Một thành viên hội đồng trả về cho giao diện. */
public record CouncilMemberResponse(
        String id,
        String userId,
        String personalId,
        String fullName,
        String email,
        CouncilRole role,
        String departmentName) {}
