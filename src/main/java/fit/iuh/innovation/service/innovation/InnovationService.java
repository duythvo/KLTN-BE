package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationStatisticsResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationService {
    InnovationResponse createInnovation(InnovationCreateRequest request);

    InnovationResponse submitInnovation(String innovationId);

    PageResponse<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword);

    InnovationResponse getInnovationById(String innovationId);

    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    InnovationStatisticsResponse getStatistics();

    InnovationRoundResponse checkInnovationRound();

    /** Every round currently accepting submissions (the author picks one when several are open). */
    java.util.List<InnovationRoundResponse> getAcceptingRounds();

    void deleteInnovation(String innovationId);

    PageResponse<InnovationResponse> getDepartmentInnovations(Pageable pageable, String roundId, String status, String keyword);

    PageResponse<InnovationResponse> getAllInnovations(Pageable pageable, String departmentId, String roundId, String status, String keyword);
}
