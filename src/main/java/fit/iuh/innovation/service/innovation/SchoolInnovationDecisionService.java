package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

public interface SchoolInnovationDecisionService {
    PageResponse<InnovationResponse> pending(
            String roundId, String departmentId, String keyword, Pageable pageable);

    InnovationResponse decide(String id, SchoolDecisionRequest request);
}
