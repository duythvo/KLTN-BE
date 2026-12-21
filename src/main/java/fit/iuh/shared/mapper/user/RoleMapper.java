package fit.iuh.shared.mapper.user;

import fit.iuh.shared.dto.request.auth.RoleRequest;
import fit.iuh.shared.dto.response.auth.RoleResponse;
import fit.iuh.shared.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** MapStruct: chuyển vai trò giữa entity và DTO. */
@Mapper(componentModel = "spring")
public interface RoleMapper {
    @Mapping(target = "permissions", ignore = true)
    Role toRole(RoleRequest request);

    RoleResponse toRoleResponse(Role role);
}
