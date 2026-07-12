package fit.iuh.service;

import fit.iuh.dto.response.innovation.InnovationListResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface InnovationService {
//    InnovationResponse createInnovation(InnovationCreateRequest request);
//
//    InnovationResponse submitInnovation(String innovationId);
//
//    Page<InnovationResponse> getMyInnovations(Pageable pageable, String status, String keyword);
//
//    InnovationResponse getInnovationById(String innovationId);
//
//    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);
//
//    Map<String, Long> getStatistics();
//
//    InnovationRoundResponse checkInnovationRound();

    Page<InnovationListResponse> getAllByUser(int page, int size);

}
