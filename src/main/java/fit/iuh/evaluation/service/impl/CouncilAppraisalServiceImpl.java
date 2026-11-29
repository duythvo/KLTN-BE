package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.dto.*;
import fit.iuh.evaluation.entity.*;
import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
import fit.iuh.evaluation.entity.enums.EmulationDecisionStatus;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.entity.enums.NominationType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.CouncilAppraisalService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class CouncilAppraisalServiceImpl implements CouncilAppraisalService {

    EmulationDossierRepository dossierRepository;
    CouncilReviewRepository councilReviewRepository;
    UserRepository userRepository;

    @Override
    @Transactional
    public CouncilReviewResponseDto reviewDossier(CouncilReviewRequestDto request, String actorPersonalId) {
        EmulationDossier dossier = dossierRepository.findById(request.getDossierId())
                .orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));

        User actor = userRepository.findByPersonalId(actorPersonalId)
                .or(() -> userRepository.findById(actorPersonalId))
                .orElse(null);

        CouncilReview review = councilReviewRepository.findByDossierId(dossier.getId())
                .orElseGet(() -> CouncilReview.builder()
                        .dossier(dossier)
                        .period(dossier.getPeriod())
                        .departmentId(dossier.getDepartmentId())
                        .build());

        review.setReviewerId(actor != null ? actor.getId() : actorPersonalId);
        review.setReviewerName(actor != null ? actor.getFullName() : actorPersonalId);
        review.setReviewStatus(request.getReviewStatus());
        review.setComments(request.getComments());
        review.setIsExceptionAccepted(Boolean.TRUE.equals(request.getIsExceptionAccepted()));
        review.setExceptionReason(request.getExceptionReason());
        review.setReviewedAt(new Date());
        review.setUpdatedBy(actorPersonalId);

        // Cập nhật trạng thái hồ sơ thi đua theo quyết định của Hội đồng
        if (request.getReviewStatus() == CouncilReviewStatus.APPROVED) {
            dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
            dossier.setCouncilNote(StringUtils.hasText(request.getComments()) ? request.getComments() : "Hội đồng cấp Trường đã thẩm định thông qua");
        } else if (request.getReviewStatus() == CouncilReviewStatus.EXCEPTION_ACCEPTED) {
            dossier.setStatus(EmulationDossierStatus.COUNCIL_APPROVED);
            dossier.setCouncilNote("Hội đồng chấp thuận đề xuất đặc cách: " + (StringUtils.hasText(request.getExceptionReason()) ? request.getExceptionReason() : request.getComments()));
        } else if (request.getReviewStatus() == CouncilReviewStatus.RETURNED) {
            dossier.setStatus(EmulationDossierStatus.RETURNED);
            dossier.setCouncilNote("Yêu cầu đơn vị điều chỉnh hồ sơ: " + request.getComments());
        } else if (request.getReviewStatus() == CouncilReviewStatus.REJECTED) {
            dossier.setStatus(EmulationDossierStatus.RETURNED);
            dossier.setCouncilNote("Hội đồng không phê duyệt hồ sơ: " + request.getComments());
        }

        dossierRepository.save(dossier);
        CouncilReview savedReview = councilReviewRepository.save(review);

        return toCouncilReviewResponseDto(savedReview);
    }

    // --- Private mappers ---

    private CouncilReviewResponseDto toCouncilReviewResponseDto(CouncilReview r) {
        return CouncilReviewResponseDto.builder()
                .id(r.getId())
                .dossierId(r.getDossier().getId())
                .periodId(r.getPeriod().getId())
                .departmentId(r.getDepartmentId())
                .reviewerId(r.getReviewerId())
                .reviewerName(r.getReviewerName())
                .reviewStatus(r.getReviewStatus())
                .comments(r.getComments())
                .isExceptionAccepted(r.getIsExceptionAccepted())
                .exceptionReason(r.getExceptionReason())
                .reviewedAt(r.getReviewedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

}
