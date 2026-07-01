package fit.iuh.mapper.user;

import fit.iuh.dto.request.PermissionRequest;
import fit.iuh.dto.response.PermissionResponse;
import fit.iuh.entity.Permission;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PermissionMapper {
    Permission toPermission(PermissionRequest request);

    PermissionResponse toPermissionResponse(Permission permission);
}
