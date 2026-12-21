package fit.iuh.shared.service.user;

import fit.iuh.shared.dto.request.auth.RoleRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.RoleResponse;
import org.springframework.data.domain.Pageable;

/** Nghiệp vụ vai trò. */
public interface RoleService {
    RoleResponse createRole(RoleRequest request);

    PageResponse<RoleResponse> getRoles(String keyword, Pageable pageable);

    void delete(String role);
}
