package fit.iuh.mapper.user;

import fit.iuh.dto.request.auth.PermissionRequest;
import fit.iuh.dto.response.auth.PermissionResponse;
import fit.iuh.entity.Permission;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PermissionMapper {
    Permission toPermission(PermissionRequest request);

    PermissionResponse toPermissionResponse(Permission permission);
}
