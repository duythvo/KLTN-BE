package fit.iuh.shared.controller.department;

import fit.iuh.shared.dto.request.department.DepartmentRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.DepartmentResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.service.department.DepartmentService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/departments")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class DepartmentController {

    DepartmentService departmentService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<DepartmentResponse> createDepartment(@RequestBody @Valid DepartmentRequest request) {
        return ApiResponse.<DepartmentResponse>builder()
                .result(departmentService.createDepartment(request))
                .build();
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<DepartmentResponse>> getDepartments(@RequestParam(required = false) String keyword,
                                                                        @RequestParam(defaultValue = "0") int page,
                                                                        @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<DepartmentResponse>>builder()
                .result(departmentService.getDepartments(keyword, pageable))
                .build();
    }

    @GetMapping("/{departmentId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<DepartmentResponse> getDepartment(@PathVariable String departmentId) {
        return ApiResponse.<DepartmentResponse>builder()
                .result(departmentService.getDepartment(departmentId))
                .build();
    }

    @PutMapping("/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<DepartmentResponse> updateDepartment(@PathVariable String departmentId,
                                                            @RequestBody @Valid DepartmentRequest request) {
        return ApiResponse.<DepartmentResponse>builder()
                .result(departmentService.updateDepartment(departmentId, request))
                .build();
    }

    /** Gán trưởng đơn vị — chỉ quản trị / Phòng TC-HC (trưởng khoa không tự gán mình). Body: {"userId": "..."}; rỗng = bỏ. */
    @PutMapping("/{departmentId}/head")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG','ADMIN_TCHC')")
    public ApiResponse<DepartmentResponse> setDepartmentHead(@PathVariable String departmentId,
                                                             @RequestBody java.util.Map<String, String> body) {
        return ApiResponse.<DepartmentResponse>builder()
                .result(departmentService.setDepartmentHead(departmentId, body == null ? null : body.get("userId")))
                .build();
    }

    @DeleteMapping("/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG','QUAN_TRI_VIEN_KHOA')")
    public ApiResponse<String> deleteDepartment(@PathVariable String departmentId) {
        departmentService.deleteDepartment(departmentId);
        return ApiResponse.<String>builder().result("Department has been deleted").build();
    }
}