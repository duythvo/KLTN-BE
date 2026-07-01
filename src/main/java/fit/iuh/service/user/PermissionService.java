package fit.iuh.service.user;

import fit.iuh.dto.request.PermissionRequest;
import fit.iuh.dto.response.PermissionResponse;

import java.util.List;

public interface PermissionService {
    PermissionResponse createPermission(PermissionRequest request);

    List<PermissionResponse> getAllPermission();

    void delete(String name);
}
