package fit.iuh.shared.service.department;

import fit.iuh.shared.dto.request.department.DepartmentRequest;
import fit.iuh.shared.dto.response.DepartmentResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

/** Nghiệp vụ khoa / đơn vị. */
public interface DepartmentService {
    DepartmentResponse createDepartment(DepartmentRequest request);

    DepartmentResponse updateDepartment(String departmentId, DepartmentRequest request);

    void deleteDepartment(String departmentId);

    DepartmentResponse getDepartment(String departmentId);

    PageResponse<DepartmentResponse> getDepartments(String keyword, Pageable pageable);
}
