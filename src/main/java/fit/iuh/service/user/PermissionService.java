package fit.iuh.service.user;

import fit.iuh.dto.request.auth.PermissionRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.PermissionResponse;
import org.springframework.data.domain.Pageable;

public interface PermissionService {
    PermissionResponse createPermission(PermissionRequest request);

    PageResponse<PermissionResponse> getAllPermission(String keyword, Pageable pageable);

    void delete(String name);
}
