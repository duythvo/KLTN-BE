package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/** Phiếu chấm thành viên gửi lên: nội dung JSON gồm điểm từng tiêu chí và nhận xét. */
public record CouncilScoreRequest(
        @NotNull(message = "Điểm thực tế không được để trống")
                @Min(value = 0, message = "Điểm thực tế phải lớn hơn hoặc bằng 0")
                @Max(value = 100, message = "Điểm thực tế phải nhỏ hơn hoặc bằng 100")
                Integer actualScore,
        String scoreLevel,
        JsonNode content) {}
