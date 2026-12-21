package fit.iuh.innovation.dto.request.innovation;

public record InnovationCoInnovationRequest(
        String coInnovatorFullName,
        String coInnovatorDepartmentName,
        String contactInfo,
        String userId) {
    public InnovationCoInnovationRequest(String name, String department, String contact) {
        this(name, department, contact, null);
    }
}
