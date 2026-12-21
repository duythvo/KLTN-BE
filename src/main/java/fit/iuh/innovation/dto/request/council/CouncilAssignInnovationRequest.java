package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Yêu cầu gán thêm sáng kiến vào hội đồng. */
public record CouncilAssignInnovationRequest(
        @NotNull(message = "Danh sách sáng kiến không được để trống")
                @NotEmpty(message = "Danh sách sáng kiến không được rỗng")
                List<String> innovationIds) {}
