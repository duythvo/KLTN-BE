package fit.iuh.innovation.service.innovation;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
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

@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
public class SchoolInnovationDecisionService {
    private final InnovationRepository innovations;
    private final InnovationMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<InnovationResponse> pending(String roundId, String departmentId, String keyword, Pageable pageable) {
        return PageResponse.from(innovations.findSchoolPending(roundId, departmentId, keyword, pageable)
                .map(mapper::toInnovationResponse));
    }

    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = {"councils", "innovations", "innovation"}, allEntries = true)
    public InnovationResponse decide(String id, SchoolDecisionRequest request) {
        throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS,
                "Duyệt trực tiếp đã dừng. Thành viên bỏ phiếu tại hội đồng Trường (cần trên 50% đồng ý); kết quả công bố tự động khi tới giai đoạn Công bố.");
    }
}
