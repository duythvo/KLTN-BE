package fit.iuh.shared.dto.request.department;

import jakarta.validation.constraints.NotBlank;

/** Yêu cầu tạo / sửa khoa. */
public record DepartmentRequest(
        @NotBlank(message = "Tên khoa/phòng ban không được để trống") String departmentName,
        @NotBlank(message = "Mã khoa/phòng ban không được để trống") String departmentCode) {}
