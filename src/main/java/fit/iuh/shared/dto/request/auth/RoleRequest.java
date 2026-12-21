package fit.iuh.shared.dto.request.auth;

import java.util.Set;

/** Yêu cầu tạo vai trò kèm danh sách quyền. */
public record RoleRequest(String name, String description, Set<String> permissions) {}
