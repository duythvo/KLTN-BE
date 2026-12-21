package fit.iuh.innovation.dto.request.innovation;

/**
 * Một đồng tác giả: người có tài khoản ({@code userId}) hoặc người ngoài hệ thống (họ tên, đơn vị).
 */
public record InnovationCoInnovationRequest(
        String coInnovatorFullName,
        String coInnovatorDepartmentName,
        String contactInfo,
        String userId) {
    public InnovationCoInnovationRequest(String name, String department, String contact) {
        this(name, department, contact, null);
    }
}
