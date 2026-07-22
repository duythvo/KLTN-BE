package fit.iuh.service.council;

import fit.iuh.dto.request.council.CouncilCreateRequest;
import fit.iuh.dto.request.council.CouncilMemberRequest;
import fit.iuh.dto.request.council.CouncilScoreRequest;
import fit.iuh.dto.request.council.CouncilUpdateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.council.CouncilInnovationResponse;
import fit.iuh.dto.response.council.CouncilResponse;
import fit.iuh.dto.response.council.CouncilResultResponse;
import fit.iuh.dto.response.council.CouncilScoreResponse;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface CouncilService {
    CouncilResponse createDepartmentCouncil(CouncilCreateRequest request);

    CouncilResponse createSchoolCouncil(CouncilCreateRequest request);

    CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request);

    CouncilResponse getCouncil(String councilId);

    PageResponse<CouncilResponse> getCouncils(String level, String departmentId, String keyword, Boolean active, Pageable pageable);

    CouncilResponse addMember(String councilId, CouncilMemberRequest request);

    CouncilResponse removeMember(String councilId, String userId);

    PageResponse<CouncilInnovationResponse> getCouncilInnovations(String councilId, Pageable pageable, String keyword);

    List<CouncilResultResponse> getCouncilResults(String councilId);

    CouncilScoreResponse scoreInnovation(String councilId, String innovationId, CouncilScoreRequest request);
}