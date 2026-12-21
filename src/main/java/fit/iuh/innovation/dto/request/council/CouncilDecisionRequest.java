package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CouncilDecisionRequest(
        @NotBlank(message = "Quyết định không được để trống")
                @Pattern(
                        regexp = "APPROVED|REJECTED",
                        message = "Quyết định phải là APPROVED hoặc REJECTED")
                String decision,
        String note) {}
