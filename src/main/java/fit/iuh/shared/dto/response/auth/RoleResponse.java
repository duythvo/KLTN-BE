package fit.iuh.shared.dto.response.auth;

import java.util.Set;

public record RoleResponse(
        String name,
        String description,
        Set<PermissionResponse> permissions
) {
}
