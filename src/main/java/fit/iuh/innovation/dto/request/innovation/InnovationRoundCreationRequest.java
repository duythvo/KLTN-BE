package fit.iuh.innovation.dto.request.innovation;

import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import java.util.Date;
import java.util.List;

/** Yêu cầu tạo / sửa đợt sáng kiến: thông tin đợt, các giai đoạn và bộ quy tắc chấm. */
public record InnovationRoundCreationRequest(
        String name,
        Date startDate,
        Date endDate,
        String description,
        String academicYear,
        InnovationRoundStatus innovationRoundStatus,
        InnovationDecisionRequest innovationDecisionRequest,
        List<InnovationPhaseRequest> innovationPhaseRequests) {}
