package fit.iuh.shared.dto.response;

public record DepartmentResponse(
        String id,
        String departmentName,
        String departmentCode,
        long userCount,
        long councilCount
) {
}