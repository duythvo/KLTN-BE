package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.mapper.InnovationMapper;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;

public interface SchoolInnovationDecisionService {
    PageResponse<InnovationResponse> pending(String roundId, String departmentId, String keyword, Pageable pageable);
    InnovationResponse decide(String id, SchoolDecisionRequest request);
}
