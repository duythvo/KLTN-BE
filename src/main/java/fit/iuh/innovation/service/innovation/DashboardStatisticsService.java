package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.response.innovation.*;
import fit.iuh.innovation.dto.response.council.CouncilProgress;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

public interface DashboardStatisticsService {
    DashboardStatisticsResponse statistics(String roundId,String departmentId,String scope);
    fit.iuh.shared.dto.response.PageResponse<InnovationResponse> records(String roundId,String departmentId,String requestedScope, String stage,String keyword,org.springframework.data.domain.Pageable pageable);
}
