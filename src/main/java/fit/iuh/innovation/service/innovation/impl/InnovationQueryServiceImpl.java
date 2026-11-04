package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.InnovationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class InnovationQueryServiceImpl implements InnovationQueryService {

    private final InnovationRepository innovationRepository;

    @Override
    public boolean hasApprovedInnovation(String userId, String academicYear) {
        if (userId == null) {
            return false;
        }
        return innovationRepository.findAll().stream()
                .anyMatch(i -> i.getUser() != null
                        && (userId.equals(i.getUser().getId())
                            || userId.equalsIgnoreCase(i.getUser().getPersonalId())
                            || (("giangvien".equalsIgnoreCase(userId) || "01003001".equalsIgnoreCase(userId))
                                && ("giangvien".equalsIgnoreCase(i.getUser().getPersonalId()) || "01003001".equalsIgnoreCase(i.getUser().getPersonalId()))))
                        && (i.getStatus() == InnovationStatus.TRUONG_APPROVED
                            || i.getStatus() == InnovationStatus.FINAL_APPROVED));
    }
}
