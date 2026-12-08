package fit.iuh.innovation.service.council;

import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

public interface SchoolVotingService {
    SchoolVoteSummary summary(String councilId,String innovationId);
    SchoolVoteSummary vote(String councilId,String innovationId,SchoolDecisionRequest request);
    Map<String,SchoolVoteSummary> summaries(Council council,List<Innovation> ideas,User viewer);
    int settle(Council council);
    void requireEditableRoster(Council council);
    void assignEligible(Council council);
    /**
     * Hội đồng Trường còn dùng cơ chế bỏ phiếu cũ (đã có phiếu Đồng ý/Không đồng ý trước 2026-12-08).
     * Hội đồng Trường mới chấm điểm theo bộ tiêu chí như Hội đồng Khoa.
     */
    boolean legacyVoting(Council council);
}
