package fit.iuh.shared.service.user;

import fit.iuh.shared.dto.request.auth.PermissionRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.PermissionResponse;
import org.springframework.data.domain.Pageable;

/** Nghiệp vụ quyền. */
public interface PermissionService {
    PermissionResponse createPermission(PermissionRequest request);

    PageResponse<PermissionResponse> getAllPermission(String keyword, Pageable pageable);

    void delete(String name);
}
