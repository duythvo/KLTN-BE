package fit.iuh.innovation.dto.request.innovation;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * Yêu cầu tạo / sửa sáng kiến: tên, nội dung, đợt, có chấm điểm không, đồng tác giả, file và {@code
 * action} (DRAFT / SUBMIT).
 */
public record InnovationCreateRequest(
        @NotBlank(message = "Tên sáng kiến không được để trống")
                String innovationName, // Tên sáng kiến
        String basicText, // Mô tả sáng kiến
        String action, // DRAF or SUBMITTED
        Boolean isScore, // Sáng kiến chấm điểm hoặc không chấm
        String sourceType, //
        List<InnovationFormDataRequest> formData,
        List<InnovationAttachmentRequest> attachments,
        List<InnovationCoInnovationRequest> coInnovations, // Người đồng sáng kiến
        String innovationRoundId) {
    public InnovationCreateRequest(
            String innovationName,
            String basicText,
            String action,
            Boolean isScore,
            String sourceType,
            List<InnovationFormDataRequest> formData,
            List<InnovationAttachmentRequest> attachments,
            List<InnovationCoInnovationRequest> coInnovations) {
        this(
                innovationName,
                basicText,
                action,
                isScore,
                sourceType,
                formData,
                attachments,
                coInnovations,
                null);
    }
}
