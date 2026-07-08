package fit.iuh.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

public record InnovationCreateRequest (
    @NotBlank(message = "Tên sáng kiến không được để trống")
     String innovationName, //Tên sáng kiến

     String basicText, // Mô tả sáng kiến

     String action, // DRAF or SUBMITTED

     Boolean isScore, // Sáng kiến chấm điểm hoặc không chấm

     String sourceType, //

     List<InnovationFormDataRequest> formData,

     List<InnovationAttachmentRequest> attachments,

     List<InnovationCoInnovationRequest> coInnovations// Người đồng sáng kiến
){}
