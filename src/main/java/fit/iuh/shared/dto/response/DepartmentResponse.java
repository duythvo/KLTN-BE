package fit.iuh.shared.dto.response;

/** Thông tin khoa trả về cho giao diện. */
public record DepartmentResponse(
        String id,
        String departmentName,
        String departmentCode,
        long userCount,
        long councilCount,
        /** Trưởng đơn vị (user id) và họ tên, null nếu chưa gán. */
        String headUserId,
        String headFullName) {}
