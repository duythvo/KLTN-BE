package fit.iuh.service.user;

import fit.iuh.dto.request.auth.RoleRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.RoleResponse;
import org.springframework.data.domain.Pageable;

public interface RoleService {
    RoleResponse createRole(RoleRequest request);

    PageResponse<RoleResponse> getRoles(String keyword, Pageable pageable);

    void delete(String role);
}
