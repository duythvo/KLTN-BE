package fit.iuh.service.innovation;

import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.dto.response.innovation.InnovationStatisticsResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationService {
    InnovationResponse createInnovation(InnovationCreateRequest request);

    InnovationResponse submitInnovation(String innovationId);

    PageResponse<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword);

    InnovationResponse getInnovationById(String innovationId);

    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    InnovationStatisticsResponse getStatistics();

    InnovationRoundResponse checkInnovationRound();

    void deleteInnovation(String innovationId);

    PageResponse<InnovationResponse> getDepartmentInnovations(Pageable pageable, String roundId, String status, String keyword);

    PageResponse<InnovationResponse> getAllInnovations(Pageable pageable, String departmentId, String roundId, String status, String keyword);
}
