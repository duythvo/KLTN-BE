package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Yêu cầu chốt kết quả một sáng kiến của hội đồng (quy trình cũ). */
public record CouncilDecisionRequest(
        @NotBlank(message = "Quyết định không được để trống")
                @Pattern(
                        regexp = "APPROVED|REJECTED",
                        message = "Quyết định phải là APPROVED hoặc REJECTED")
                String decision,
        String note) {}
