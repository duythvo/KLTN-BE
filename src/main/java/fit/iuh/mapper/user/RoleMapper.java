package fit.iuh.mapper.user;

import fit.iuh.dto.request.RoleRequest;
import fit.iuh.dto.response.RoleResponse;
import fit.iuh.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {
    @Mapping(target = "permissions", ignore = true)
    Role toRole(RoleRequest request);

    RoleResponse toRoleResponse(Role role);
}