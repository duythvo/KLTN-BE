package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.response.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.shared.exception.*;
import java.util.*;

public interface DashboardStatisticsService {
    DashboardStatisticsResponse statistics(String roundId, String departmentId, String scope);

    fit.iuh.shared.dto.response.PageResponse<InnovationResponse> records(
            String roundId,
            String departmentId,
            String requestedScope,
            String stage,
            String keyword,
            org.springframework.data.domain.Pageable pageable);
}
