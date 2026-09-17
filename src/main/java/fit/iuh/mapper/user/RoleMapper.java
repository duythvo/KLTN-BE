package fit.iuh.mapper.user;

import fit.iuh.dto.request.auth.RoleRequest;
import fit.iuh.dto.response.auth.RoleResponse;
import fit.iuh.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {
    @Mapping(target = "permissions", ignore = true)
    Role toRole(RoleRequest request);

    RoleResponse toRoleResponse(Role role);
}