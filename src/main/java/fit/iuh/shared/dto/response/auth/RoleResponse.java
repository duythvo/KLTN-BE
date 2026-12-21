package fit.iuh.shared.dto.response.auth;

import java.util.Set;

/** Thông tin vai trò trả về cho giao diện. */
public record RoleResponse(String name, String description, Set<PermissionResponse> permissions) {}
