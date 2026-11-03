package fit.iuh.shared.mapper.user;

import fit.iuh.shared.dto.request.auth.PermissionRequest;
import fit.iuh.shared.dto.response.auth.PermissionResponse;
import fit.iuh.shared.entity.Permission;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PermissionMapper {
    Permission toPermission(PermissionRequest request);

    PermissionResponse toPermissionResponse(Permission permission);
}
