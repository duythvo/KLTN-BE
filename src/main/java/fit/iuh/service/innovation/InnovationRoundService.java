package fit.iuh.service.innovation;

import fit.iuh.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationRoundCreationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.dto.response.InnovationOperationWindowResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationRoundService{
    InnovationOperationWindowResponse getOperationWindow(String innovationRoundId);
    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);
    PageResponse<InnovationRoundResponse> getAll(String keyword, String status, String year, Boolean active, Pageable pageable);
    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);
    void deleteInnovationRound(String innovationRoundId);
    InnovationRoundCreationResponse updateInnovationRound(String innovationRoundId, InnovationRoundCreationRequest request);
}
