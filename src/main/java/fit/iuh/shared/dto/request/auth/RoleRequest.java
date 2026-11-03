package fit.iuh.shared.dto.request.auth;

import java.util.Set;

public record RoleRequest(
        String name,
        String description,
        Set<String> permissions
) {
}
