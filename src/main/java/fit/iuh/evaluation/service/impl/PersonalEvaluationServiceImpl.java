package fit.iuh.evaluation.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PartyCellReview;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PartyCellReviewRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.PersonalEvaluationService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class PersonalEvaluationServiceImpl implements PersonalEvaluationService {

    PersonalEvaluationRepository evaluationRepository;
    EvaluationPeriodRepository periodRepository;
    PartyCellReviewRepository partyReviewRepository;
    UserRepository userRepository;
    AuditLogRepository auditLogRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional
    public PersonalEvaluationResponseDto getMyEvaluation(String periodId, String actorPersonalId) {
        User user = getUserByPersonalId(actorPersonalId);
        EvaluationPeriod period = getPeriodById(periodId);

        Optional<PersonalEvaluation> existing = evaluationRepository.findByPeriodIdAndUserId(periodId, user.getId());
        if (existing.isPresent()) {
            PersonalEvaluation existingEval = existing.get();
            // Chuẩn hóa legacy enum sang biểu mẫu chuẩn IUH (docs/vienchuc/bieumau)
            if (existingEval.getFormType() == EvaluationFormType.MAU_02_VIEN_CHUC) {
                existingEval.setFormType(EvaluationFormType.MAU_01_VIEN_CHUC);
                existingEval = evaluationRepository.save(existingEval);
            } else if (existingEval.getFormType() == EvaluationFormType.MAU_06_NGUOI_LAO_DONG) {
                existingEval.setFormType(EvaluationFormType.MAU_02_NGUOI_LAO_DONG);
                existingEval = evaluationRepository.save(existingEval);
            }
            return toResponseDto(existingEval, user);
        }

        // Xác định biểu mẫu mặc định theo đối tượng: Người lao động dùng Mẫu 02, Viên chức dùng Mẫu 01
        boolean isNld = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> r.getName() != null && (r.getName().contains("NGUOI_LAO_DONG") || r.getName().contains("NLD")));
        EvaluationFormType defaultForm = isNld ? EvaluationFormType.MAU_02_NGUOI_LAO_DONG : EvaluationFormType.MAU_01_VIEN_CHUC;

        // Tạo bản nháp mặc định (DRAFT) với thông tin sẵn có từ User
        PersonalEvaluation draft = PersonalEvaluation.builder()
                .period(period)
                .userId(user.getId())
                .formType(defaultForm)
                .status(PersonalEvaluationStatus.DRAFT)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .isManager(Boolean.TRUE.equals(user.getIsManager()))
                .isPartyMember(Boolean.TRUE.equals(user.getIsPartyMember()))
                .partyCellId(user.getPartyCellId())
                .createdBy(actorPersonalId)
                .build();

        PersonalEvaluation saved = evaluationRepository.save(draft);
        return toResponseDto(saved, user);
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto saveDraft(PersonalEvaluationRequestDto request, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        EvaluationPeriod period = getPeriodById(request.getPeriodId());

        String targetUserId = (Boolean.TRUE.equals(request.getIsProxy()) && request.getProxyTargetUserId() != null)
                ? request.getProxyTargetUserId()
                : actor.getId();

        User targetUser = userRepository.findById(targetUserId)
                .or(() -> userRepository.findByPersonalId(targetUserId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + targetUserId + "] không tồn tại trong hệ thống IUH"));

        PersonalEvaluation evaluation = evaluationRepository
                .findByPeriodIdAndUserId(period.getId(), targetUser.getId())
                .orElseGet(() -> PersonalEvaluation.builder()
                        .period(period)
                        .userId(targetUser.getId())
                        .status(PersonalEvaluationStatus.DRAFT)
                        .createdBy(actorPersonalId)
                        .build());

        if (evaluation.getStatus() != PersonalEvaluationStatus.DRAFT && evaluation.getStatus() != PersonalEvaluationStatus.RETURNED) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã nộp, không thể chỉnh sửa bản nháp");
        }

        updateEvaluationFields(evaluation, request, actor, targetUser);
        evaluation.setUpdatedBy(actorPersonalId);
        PersonalEvaluation saved = evaluationRepository.save(evaluation);

        return toResponseDto(saved, targetUser);
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto submitEvaluation(PersonalEvaluationRequestDto request, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        EvaluationPeriod period = getPeriodById(request.getPeriodId());

        // Kiểm tra hạn chót nộp hồ sơ cá nhân (10/7)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hiện không ở trạng thái mở");
        }
        if (period.getPersonalDeadline() != null && new Date().after(period.getPersonalDeadline())) {
            throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, "Đã quá hạn chót nộp hồ sơ tự đánh giá cá nhân (10/7)");
        }

        String targetUserId;
        boolean isProxy = Boolean.TRUE.equals(request.getIsProxy());
        if (isProxy) {
            if (request.getProxyTargetUserId() == null || request.getProxyTargetUserId().isBlank()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Khi nộp hộ bắt buộc phải chọn cán bộ được nộp hộ");
            }
            if (request.getProxySignatureScanUrl() == null || request.getProxySignatureScanUrl().isBlank()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Khi nộp hộ bắt buộc phải tải lên bản scan chữ ký xác nhận của cán bộ");
            }
            targetUserId = request.getProxyTargetUserId();
        } else {
            targetUserId = actor.getId();
        }

        User targetUser = userRepository.findById(targetUserId)
                .or(() -> userRepository.findByPersonalId(targetUserId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + targetUserId + "] không tồn tại trong hệ thống IUH"));

        PersonalEvaluation evaluation = evaluationRepository
                .findByPeriodIdAndUserId(period.getId(), targetUser.getId())
                .orElseGet(() -> PersonalEvaluation.builder()
                        .period(period)
                        .userId(targetUser.getId())
                        .createdBy(actorPersonalId)
                        .build());

        updateEvaluationFields(evaluation, request, actor, targetUser);

        evaluation.setStatus(PersonalEvaluationStatus.SUBMITTED);
        evaluation.setSubmittedAt(new Date());
        evaluation.setReturnReason(null); // Xóa lý do trả về nếu nộp lại
        evaluation.setUpdatedBy(actorPersonalId);

        PersonalEvaluation saved = evaluationRepository.save(evaluation);

        // Ghi AuditLog
        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorPersonalId)
                    .actorRole(isProxy ? "PROXY_SECRETARY" : "EMPLOYEE")
                    .actionType(isProxy ? "PROXY_SUBMIT_PERSONAL_EVALUATION" : "SUBMIT_PERSONAL_EVALUATION")
                    .targetEntityType("PersonalEvaluation")
                    .targetEntityId(saved.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson(
                            "userId", targetUser != null ? targetUser.getPersonalId() : null,
                            "selfRating", saved.getSelfRating() != null ? saved.getSelfRating().name() : null,
                            "isProxy", isProxy
                    ))
                    .build());
        } catch (Exception logEx) {
            log.warn("Lỗi ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(saved, targetUser);
    }

    @Override
    @Transactional(readOnly = true)
    public PersonalEvaluationResponseDto getEvaluationById(String evaluationId, String actorPersonalId) {
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ tự đánh giá không tồn tại"));

        User targetUser = userRepository.findById(eval.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));

        return toResponseDto(eval, targetUser);
    }

    @Override
    @Transactional
    public PartyCellReviewResponseDto submitPartyCellReview(PartyCellReviewRequestDto request, String reviewerPersonalId) {
        User reviewer = getUserByPersonalId(reviewerPersonalId);
        PersonalEvaluation eval = evaluationRepository.findById(request.getEvaluationId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));

        if (!Boolean.TRUE.equals(eval.getIsPartyMember()) || !Boolean.TRUE.equals(eval.getIsManager())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ này không thuộc đối tượng cán bộ quản lý là Đảng viên");
        }

        PartyCellReview review = partyReviewRepository.findByEvaluation_Id(eval.getId())
                .orElseGet(() -> PartyCellReview.builder()
                        .evaluation(eval)
                        .partyCellId(eval.getPartyCellId() != null ? eval.getPartyCellId() : "DEFAULT")
                        .build());

        review.setReviewerId(reviewer.getId());
        review.setPoliticalMoralAssessment(request.getPoliticalMoralAssessment());
        review.setLeadershipAssessment(request.getLeadershipAssessment());
        review.setSuggestedRating(request.getSuggestedRating());
        review.setReviewedAt(new Date());

        PartyCellReview savedReview = partyReviewRepository.save(review);

        // Chuyển trạng thái hồ sơ cá nhân sang PARTY_REVIEWED
        eval.setStatus(PersonalEvaluationStatus.PARTY_REVIEWED);
        evaluationRepository.save(eval);

        // Ghi AuditLog
        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(reviewerPersonalId)
                    .actorRole("PARTY_CELL_LEADER")
                    .actionType("SUBMIT_PARTY_CELL_REVIEW")
                    .targetEntityType("PersonalEvaluation")
                    .targetEntityId(eval.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson("suggestedRating", request.getSuggestedRating() != null ? request.getSuggestedRating().name() : null))
                    .build());
        } catch (Exception logEx) {
            log.warn("Lỗi ghi audit log: {}", logEx.getMessage());
        }

        return PartyCellReviewResponseDto.builder()
                .id(savedReview.getId())
                .evaluationId(eval.getId())
                .partyCellId(savedReview.getPartyCellId())
                .reviewerId(reviewer.getId())
                .reviewerName(reviewer.getFullName())
                .politicalMoralAssessment(savedReview.getPoliticalMoralAssessment())
                .leadershipAssessment(savedReview.getLeadershipAssessment())
                .suggestedRating(savedReview.getSuggestedRating())
                .reviewedAt(savedReview.getReviewedAt())
                .build();
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto returnEvaluation(String evaluationId, String reason, String actorPersonalId) {
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));

        eval.setStatus(PersonalEvaluationStatus.RETURNED);
        eval.setReturnReason(reason);
        eval.setUpdatedBy(actorPersonalId);
        PersonalEvaluation saved = evaluationRepository.save(eval);

        User targetUser = userRepository.findById(eval.getUserId()).orElse(null);

        // Audit Log
        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorPersonalId)
                    .actorRole("MANAGER")
                    .actionType("RETURN_PERSONAL_EVALUATION")
                    .targetEntityType("PersonalEvaluation")
                    .targetEntityId(eval.getId())
                    .status("SUCCESS")
                    .detailsJson(JsonUtils.mapToJson("reason", reason))
                    .build());
        } catch (Exception logEx) {
            log.warn("Lỗi ghi audit log: {}", logEx.getMessage());
        }

        return toResponseDto(saved, targetUser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId) {
        List<User> usersInDept = userRepository.findByDepartment_Id(departmentId);
        List<PersonalEvaluationResponseDto> list = new ArrayList<>();

        for (User u : usersInDept) {
            evaluationRepository.findByPeriodIdAndUserId(periodId, u.getId())
                    .ifPresent(eval -> list.add(toResponseDto(eval, u)));
        }
        return list;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsForPartyCell(String periodId, String partyCellId) {
        List<PersonalEvaluation> evals = evaluationRepository.findByPeriodIdAndPartyCellId(periodId, partyCellId);
        return evals.stream()
                .filter(e -> Boolean.TRUE.equals(e.getIsManager()) && Boolean.TRUE.equals(e.getIsPartyMember()))
                .map(e -> {
                    User u = userRepository.findById(e.getUserId()).orElse(null);
                    return toResponseDto(e, u);
                })
                .toList();
    }

    private void updateEvaluationFields(PersonalEvaluation eval, PersonalEvaluationRequestDto request, User actor, User targetUser) {
        EvaluationFormType requestedForm = request.getFormType();
        if (requestedForm == EvaluationFormType.MAU_02_VIEN_CHUC) {
            requestedForm = EvaluationFormType.MAU_01_VIEN_CHUC;
        } else if (requestedForm == EvaluationFormType.MAU_06_NGUOI_LAO_DONG) {
            requestedForm = EvaluationFormType.MAU_02_NGUOI_LAO_DONG;
        }
        eval.setFormType(requestedForm != null ? requestedForm : EvaluationFormType.MAU_01_VIEN_CHUC);
        eval.setSelfRating(request.getSelfRating() != null ? request.getSelfRating() : AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU);
        eval.setStrengths(request.getStrengths());
        eval.setWeaknesses(request.getWeaknesses());
        eval.setRemedies(request.getRemedies());
        eval.setCriteriaScoresJson(request.getCriteriaScoresJson());

        // Phân loại đảng viên / quản lý từ targetUser
        eval.setIsManager(Boolean.TRUE.equals(targetUser.getIsManager()));
        eval.setIsPartyMember(Boolean.TRUE.equals(targetUser.getIsPartyMember()));
        eval.setPartyCellId(targetUser.getPartyCellId());

        // Đăng ký danh hiệu
        if (request.getRegisteredTitles() != null) {
            try {
                eval.setRegisteredTitlesJson(objectMapper.writeValueAsString(request.getRegisteredTitles()));
            } catch (Exception ignored) {
            }
        }

        // Nhập hộ
        if (Boolean.TRUE.equals(request.getIsProxy())) {
            eval.setIsProxy(true);
            eval.setProxyUserId(actor.getId());
            eval.setProxySignatureScanUrl(request.getProxySignatureScanUrl());
        } else {
            eval.setIsProxy(false);
            eval.setProxyUserId(null);
            eval.setProxySignatureScanUrl(null);
        }
    }

    private PersonalEvaluationResponseDto toResponseDto(PersonalEvaluation eval, User targetUser) {
        EvaluationPeriod period = eval.getPeriod();
        Department dept = (targetUser != null) ? targetUser.getDepartment() : null;

        List<String> titles = new ArrayList<>();
        if (eval.getRegisteredTitlesJson() != null && !eval.getRegisteredTitlesJson().isBlank()) {
            try {
                titles = objectMapper.readValue(eval.getRegisteredTitlesJson(), new TypeReference<List<String>>() {});
            } catch (Exception ignored) {
            }
        }

        String proxyUserName = null;
        if (Boolean.TRUE.equals(eval.getIsProxy()) && eval.getProxyUserId() != null) {
            proxyUserName = userRepository.findById(eval.getProxyUserId())
                    .map(User::getFullName)
                    .orElse(null);
        }

        // Nhận xét chi bộ nếu có
        PartyCellReviewResponseDto partyReviewDto = null;
        Optional<PartyCellReview> reviewOpt = partyReviewRepository.findByEvaluation_Id(eval.getId());
        if (reviewOpt.isPresent()) {
            PartyCellReview r = reviewOpt.get();
            String revName = userRepository.findById(r.getReviewerId()).map(User::getFullName).orElse(null);
            partyReviewDto = PartyCellReviewResponseDto.builder()
                    .id(r.getId())
                    .evaluationId(eval.getId())
                    .partyCellId(r.getPartyCellId())
                    .reviewerId(r.getReviewerId())
                    .reviewerName(revName)
                    .politicalMoralAssessment(r.getPoliticalMoralAssessment())
                    .leadershipAssessment(r.getLeadershipAssessment())
                    .suggestedRating(r.getSuggestedRating())
                    .reviewedAt(r.getReviewedAt())
                    .build();
        }

        return PersonalEvaluationResponseDto.builder()
                .id(eval.getId())
                .periodId(period != null ? period.getId() : null)
                .academicYear(period != null ? period.getAcademicYear() : null)
                .periodName(period != null ? period.getName() : null)
                .userId(eval.getUserId())
                .personalId(targetUser != null ? targetUser.getPersonalId() : "")
                .fullName(targetUser != null ? targetUser.getFullName() : "")
                .departmentName(dept != null ? dept.getDepartmentName() : "")
                .formType(eval.getFormType())
                .status(eval.getStatus())
                .selfRating(eval.getSelfRating())
                .registeredTitles(titles)
                .strengths(eval.getStrengths())
                .weaknesses(eval.getWeaknesses())
                .remedies(eval.getRemedies())
                .criteriaScoresJson(eval.getCriteriaScoresJson())
                .isProxy(eval.getIsProxy())
                .proxyUserId(eval.getProxyUserId())
                .proxyUserName(proxyUserName)
                .proxySignatureScanUrl(eval.getProxySignatureScanUrl())
                .isManager(eval.getIsManager())
                .isPartyMember(eval.getIsPartyMember())
                .partyCellId(eval.getPartyCellId())
                .returnReason(eval.getReturnReason())
                .submittedAt(eval.getSubmittedAt())
                .createdAt(eval.getCreatedAt())
                .updatedAt(eval.getUpdatedAt())
                .partyCellReview(partyReviewDto)
                .build();
    }

    private User getUserByPersonalId(String personalId) {
        return userRepository.findByPersonalId(personalId)
                .or(() -> userRepository.findById(personalId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Mã nhân sự [" + personalId + "] không tồn tại trong hệ thống IUH"));
    }

    private EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }
}
