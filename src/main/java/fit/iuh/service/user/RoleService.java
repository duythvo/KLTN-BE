package fit.iuh.service.user;

import fit.iuh.dto.request.RoleRequest;
import fit.iuh.dto.response.RoleResponse;

import java.util.List;

public interface RoleService {
    RoleResponse createRole(RoleRequest request);

    List<RoleResponse> getRoles();

    void delete(String role);
}
