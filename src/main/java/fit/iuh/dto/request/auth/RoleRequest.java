package fit.iuh.dto.request.auth;

import java.util.Set;

public record RoleRequest(
        String name,
        String description,
        Set<String> permissions
) {
}
