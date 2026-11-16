package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.InnovationOperationWindowResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationRoundService{
    InnovationOperationWindowResponse getOperationWindow(String innovationRoundId);
    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);
    PageResponse<InnovationRoundResponse> getAll(String keyword, String status, String year, Boolean active, Pageable pageable);
    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);
    void deleteInnovationRound(String innovationRoundId);
    InnovationRoundCreationResponse updateInnovationRound(String innovationRoundId, InnovationRoundCreationRequest request);
    InnovationRoundCreationResponse activateInnovationRound(String innovationRoundId);
    int activateDueInnovationRounds();
}
