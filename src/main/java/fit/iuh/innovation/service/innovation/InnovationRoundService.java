package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationRoundService{
    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);
    PageResponse<InnovationRoundResponse> getAll(String keyword, String status, String year, Boolean active, Pageable pageable);
    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);
    void deleteInnovationRound(String innovationRoundId);
    InnovationRoundCreationResponse updateInnovationRound(String innovationRoundId, InnovationRoundCreationRequest request);
}
