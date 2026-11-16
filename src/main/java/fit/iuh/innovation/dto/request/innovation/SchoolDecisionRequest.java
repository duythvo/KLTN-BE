package fit.iuh.innovation.dto.request.innovation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SchoolDecisionRequest(@NotNull Boolean approved, @Size(max = 10000) String reason) {}
