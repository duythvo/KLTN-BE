package fit.iuh.innovation.dto.response.innovation;

import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import java.util.Date;

/** Thông tin sáng kiến trả về cho giao diện. */
public record InnovationResponse(
        String id,
        String innovationName,
        String basicText,
        InnovationStatus status,
        Boolean isScore,
        Date createdAt,
        Date updatedAt,
        String createdBy,
        String updateBy,
        InnovationRoundResponse innovationRoundResponse,
        java.util.List<fit.iuh.innovation.dto.request.innovation.InnovationCoInnovationRequest>
                coInnovations,
        String authorId,
        String authorName,
        String authorEmail,
        String departmentName,
        /** Quyết định công bố (null: chưa công bố). */
        String recognitionDecisionId,
        String recognitionDecisionNumber,
        java.time.LocalDate recognitionIssuedDate,
        /** Nộp trong khoảng "Nộp trễ đến". */
        Boolean lateSubmitted) {
    public InnovationResponse(
            String id,
            String name,
            String text,
            InnovationStatus status,
            Boolean isScore,
            Date createdAt,
            Date updatedAt,
            String createdBy,
            String updateBy,
            InnovationRoundResponse round,
            java.util.List<fit.iuh.innovation.dto.request.innovation.InnovationCoInnovationRequest>
                    coauthors) {
        this(
                id, name, text, status, isScore, createdAt, updatedAt, createdBy, updateBy, round,
                coauthors, null, null, null, null, null, null, null, null);
    }

    @com.fasterxml.jackson.annotation.JsonProperty("coAuthorCount")
    public int coAuthorCount() {
        return coInnovations == null ? 0 : coInnovations.size();
    }
}
