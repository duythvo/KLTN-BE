package fit.iuh.service.innovation;

import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import org.springframework.data.domain.Pageable;

import java.util.Map;

public interface InnovationService {
    InnovationResponse createInnovation(InnovationCreateRequest request);

    InnovationResponse submitInnovation(String innovationId);

    PageResponse<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword);

    InnovationResponse getInnovationById(String innovationId);

    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    Map<String, Long> getStatistics();

    InnovationRoundResponse checkInnovationRound();
}
