package fit.iuh.service;

import fit.iuh.dto.request.InnovationCreateRequest;
import fit.iuh.dto.request.InnovationRequest;
import fit.iuh.dto.response.innovation.InnovationListResponse;
import fit.iuh.dto.response.innovation.InnovationResponse;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Map;

public interface InnovationService {
    InnovationResponse createInnovation(InnovationCreateRequest request);

    InnovationResponse getInnovationById(String innovationId);

    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    Map<String, Long> getStatistics();

    Page<InnovationListResponse> getAllByUser(int page, int size);


}
