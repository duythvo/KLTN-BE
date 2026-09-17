package fit.iuh.dto.response.council;

import java.util.Set;

public record CouncilMemberResponse(
        String id,
        String userId,
        String personalId,
        String fullName,
        Set<String> roles
) {
}