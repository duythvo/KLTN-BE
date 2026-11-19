package fit.iuh.evaluation.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PartyCellReview;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PartyCellReviewRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.EvaluationEligibilityService;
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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class PersonalEvaluationServiceImpl implements PersonalEvaluationService {

    PersonalEvaluationRepository evaluationRepository;
    EvaluationPeriodRepository periodRepository;
    PartyCellReviewRepository partyReviewRepository;
    UserRepository userRepository;
    EvaluationEligibilityService eligibilityService;
    DisciplineRecordRepository disciplineRecordRepository;
    MonthlyRatingRepository monthlyRatingRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    /** A staff member may declare only once all 12 months of the period have a monthly rating. */
    static final int REQUIRED_RATED_MONTHS = 12;

    private int countRatedMonths(String userId, String periodId) {
        if (userId == null || periodId == null) return 0;
        return (int) monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc(userId, periodId).stream()
                .map(r -> r.getYear() + "-" + r.getMonth()).distinct().count();
    }

    private void requireTwelveRatedMonths(String userId, String periodId) {
        int rated = countRatedMonths(userId, periodId);
        if (rated < REQUIRED_RATED_MONTHS)
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Chưa đủ 12 tháng xếp loại nên chưa được kê khai (hiện có " + rated + "/12 tháng).");
    }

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
        requireTwelveRatedMonths(targetUser.getId(), period.getId());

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

        return toResponseDtoFast(saved, targetUser, null);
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
        requireTwelveRatedMonths(targetUser.getId(), period.getId());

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


        return toResponseDto(saved, targetUser);
    }

    @Override
    @Transactional(readOnly = true)
    public PersonalEvaluationResponseDto getEvaluationById(String evaluationId, String actorPersonalId) {
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ tự đánh giá không tồn tại"));

        User targetUser = userRepository.findById(eval.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
        // the owner, or someone whose role reviews dossiers (same set as the department/party-cell lists)
        boolean owner = targetUser.getPersonalId() != null && targetUser.getPersonalId().equals(actorPersonalId);
        boolean reviewer = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication()
                .getAuthorities().stream().anyMatch(a -> DOSSIER_REVIEWER_ROLES.contains(a.getAuthority()));
        if (!owner && !reviewer) throw new AppException(ErrorCode.UNAUTHORIZED);

        return toResponseDto(eval, targetUser);
    }

    private static final java.util.Set<String> DOSSIER_REVIEWER_ROLES = java.util.Set.of(
            "ROLE_ADMIN", "ROLE_QUAN_TRI_VIEN_HE_THONG", "ROLE_ADMIN_TCHC", "ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI",
            "ROLE_THU_KY", "ROLE_QUAN_TRI_VIEN_KHOA", "ROLE_BI_THU_CHI_BO", "ROLE_CHI_UY_VIEN",
            "ROLE_TV_HOI_DONG_TRUONG", "ROLE_CHU_TICH_HD_TRUONG");

    @Override
    @Transactional
    public PartyCellReviewResponseDto submitPartyCellReview(PartyCellReviewRequestDto request, String reviewerPersonalId) {
        User reviewer = getUserByPersonalId(reviewerPersonalId);
        PersonalEvaluation eval = evaluationRepository.findById(request.getEvaluationId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));

        if (!Boolean.TRUE.equals(eval.getIsPartyMember())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ này không thuộc đối tượng Đảng viên");
        }

        PartyCellReview review = partyReviewRepository.findByEvaluation_Id(eval.getId())
                .orElseGet(() -> PartyCellReview.builder()
                        .evaluation(eval)
                        .partyCellId(eval.getPartyCellId() != null ? eval.getPartyCellId() : "DEFAULT")
                        .build());

        review.setReviewerId(reviewer.getId());
        review.setPoliticalMoralAssessment(request.getPoliticalMoralAssessment());
        review.setDutyAssessment(request.getDutyAssessment());
        review.setLeadershipAssessment(request.getLeadershipAssessment());
        review.setWeaknesses(request.getWeaknesses());
        review.setSuggestedRating(request.getSuggestedRating());
        review.setSignatureUrl(request.getSignatureUrl() != null ? request.getSignatureUrl() : reviewer.getSignatureUrl());
        review.setReviewedAt(new Date());

        PartyCellReview savedReview = partyReviewRepository.save(review);

        // Chuyển trạng thái hồ sơ cá nhân sang PARTY_REVIEWED
        eval.setStatus(PersonalEvaluationStatus.PARTY_REVIEWED);
        evaluationRepository.save(eval);


        return PartyCellReviewResponseDto.builder()
                .id(savedReview.getId())
                .evaluationId(eval.getId())
                .partyCellId(savedReview.getPartyCellId())
                .reviewerId(reviewer.getId())
                .reviewerName(reviewer.getFullName())
                .politicalMoralAssessment(savedReview.getPoliticalMoralAssessment())
                .dutyAssessment(savedReview.getDutyAssessment())
                .leadershipAssessment(savedReview.getLeadershipAssessment())
                .weaknesses(savedReview.getWeaknesses())
                .suggestedRating(savedReview.getSuggestedRating())
                .signatureUrl(savedReview.getSignatureUrl())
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


        return toResponseDto(saved, targetUser);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId) {
        List<User> usersInDept = userRepository.findByDepartment_Id(departmentId);
        if (usersInDept.isEmpty()) return List.of();

        Map<String, User> userMap = usersInDept.stream()
                .collect(Collectors.toMap(User::getId, u -> u, (u1, u2) -> u1));
        List<String> userIds = new ArrayList<>(userMap.keySet());

        List<PersonalEvaluation> evals = evaluationRepository.findByPeriodIdAndUserIdIn(periodId, userIds);
        List<PersonalEvaluation> nonDrafts = evals.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT)
                .toList();
        if (nonDrafts.isEmpty()) return List.of();

        List<String> evalIds = nonDrafts.stream().map(PersonalEvaluation::getId).toList();
        Map<String, PartyCellReview> reviewMap = partyReviewRepository.findByEvaluation_IdIn(evalIds).stream()
                .collect(Collectors.toMap(r -> r.getEvaluation().getId(), r -> r, (r1, r2) -> r1));

        return nonDrafts.stream()
                .map(e -> toResponseDtoFast(e, userMap.get(e.getUserId()), reviewMap.get(e.getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsForPartyCell(String periodId, String partyCellId) {
        List<PersonalEvaluation> evals;

        if (partyCellId != null && !partyCellId.isBlank() && !partyCellId.equalsIgnoreCase("ALL")) {
            // Kiểm tra xem partyCellId có phải là departmentId không
            List<User> deptUsers = userRepository.findByDepartment_Id(partyCellId);
            if (!deptUsers.isEmpty()) {
                List<String> allowedUserIds = deptUsers.stream().map(User::getId).toList();
                evals = evaluationRepository.findByPeriodIdAndUserIdIn(periodId, allowedUserIds);
            } else {
                evals = evaluationRepository.findByPeriodIdAndPartyCellId(periodId, partyCellId);
                if (evals.isEmpty()) {
                    evals = evaluationRepository.findByPeriodId(periodId);
                }
            }
        } else {
            evals = evaluationRepository.findByPeriodId(periodId);
        }

        List<PersonalEvaluation> partyEvals = evals.stream()
                .filter(e -> Boolean.TRUE.equals(e.getIsPartyMember()))
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT)
                .toList();
        if (partyEvals.isEmpty()) return List.of();

        List<String> userIds = partyEvals.stream().map(PersonalEvaluation::getUserId).distinct().toList();
        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u, (u1, u2) -> u1));

        List<String> evalIds = partyEvals.stream().map(PersonalEvaluation::getId).toList();
        Map<String, PartyCellReview> reviewMap = partyReviewRepository.findByEvaluation_IdIn(evalIds).stream()
                .collect(Collectors.toMap(r -> r.getEvaluation().getId(), r -> r, (r1, r2) -> r1));

        return partyEvals.stream()
                .map(e -> toResponseDtoFast(e, userMap.get(e.getUserId()), reviewMap.get(e.getId())))
                .toList();
    }

    private PersonalEvaluationResponseDto toResponseDtoFast(PersonalEvaluation eval, User targetUser, PartyCellReview review) {
        EvaluationPeriod period = eval.getPeriod();
        Department dept = (targetUser != null) ? targetUser.getDepartment() : null;

        List<String> titles = new ArrayList<>();
        if (eval.getRegisteredTitlesJson() != null && !eval.getRegisteredTitlesJson().isBlank()) {
            try {
                titles = objectMapper.readValue(eval.getRegisteredTitlesJson(), new TypeReference<List<String>>() {});
            } catch (Exception ignored) {
            }
        }

        PartyCellReviewResponseDto partyReviewDto = null;
        if (review != null) {
            partyReviewDto = PartyCellReviewResponseDto.builder()
                    .id(review.getId())
                    .evaluationId(eval.getId())
                    .partyCellId(review.getPartyCellId())
                    .reviewerId(review.getReviewerId())
                    .reviewerName(review.getReviewerId() != null ? "Bí thư / Cấp ủy" : null)
                    .politicalMoralAssessment(review.getPoliticalMoralAssessment())
                    .dutyAssessment(review.getDutyAssessment())
                    .leadershipAssessment(review.getLeadershipAssessment())
                    .weaknesses(review.getWeaknesses())
                    .suggestedRating(review.getSuggestedRating())
                    .signatureUrl(review.getSignatureUrl())
                    .reviewedAt(review.getReviewedAt())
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
                .proxySignatureScanUrl(eval.getProxySignatureScanUrl())
                .isManager(eval.getIsManager())
                .isPartyMember(eval.getIsPartyMember())
                .partyCellId(eval.getPartyCellId())
                .returnReason(eval.getReturnReason())
                .unitRating(eval.getUnitRating())
                .unitRatingNote(eval.getUnitRatingNote())
                .signatureUrl(eval.getSignatureUrl())
                .signedAt(eval.getSignedAt())
                .submittedAt(eval.getSubmittedAt())
                .cstdcsReportJson(eval.getCstdcsReportJson())
                .partyCellReview(partyReviewDto)
                .workingMonths(12)
                .ratedMonths(countRatedMonths(eval.getUserId(), period != null ? period.getId() : null))
                .isUnderSixMonths(false)
                .hasActiveDiscipline(false)
                .isEligibleForEmulation(true)
                .countMonthsA(0L)
                .countMonthsB(0L)
                .countMonthsC(0L)
                .countMonthsD(0L)
                .createdAt(eval.getCreatedAt())
                .updatedAt(eval.getUpdatedAt())
                .build();
    }

    private void updateEvaluationFields(PersonalEvaluation eval, PersonalEvaluationRequestDto request, User actor, User targetUser) {
        EvaluationFormType requestedForm = request.getFormType();
        if (requestedForm == EvaluationFormType.MAU_02_VIEN_CHUC) {
            requestedForm = EvaluationFormType.MAU_01_VIEN_CHUC;
        } else if (requestedForm == EvaluationFormType.MAU_06_NGUOI_LAO_DONG) {
            requestedForm = EvaluationFormType.MAU_02_NGUOI_LAO_DONG;
        }

        // 1. Kiểm tra kỷ luật & tính đủ điều kiện thi đua (Data Integrity Layer)
        PersonalEvaluationSnapshot snapshot = null;
        EligibilityResult ldttResult = null;
        try {
            if (eval.getPeriod() != null && targetUser != null && eligibilityService != null) {
                snapshot = eligibilityService.buildPersonalSnapshot(targetUser.getId(), eval.getPeriod().getId());
                ldttResult = eligibilityService.evaluatePersonalLdtt(targetUser.getId(), eval.getPeriod().getId());
            }
        } catch (Exception ex) {
            log.warn("Không thể tra cứu điều kiện thẩm định cho user {}: {}", targetUser != null ? targetUser.getId() : null, ex.getMessage());
        }

        boolean hasActiveDiscipline = snapshot != null && snapshot.maxDisciplineSeverity() != null &&
                snapshot.maxDisciplineSeverity().isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND);

        // Chặn: Bị kỷ luật thì KHÔNG được tự xếp loại "Hoàn thành xuất sắc nhiệm vụ"
        if (hasActiveDiscipline && request.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Cán bộ có quyết định kỷ luật trong năm học (" + snapshot.maxDisciplineSeverity().name() +
                    ") không được tự xếp loại Hoàn thành xuất sắc nhiệm vụ");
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

        // Đăng ký danh hiệu thi đua:
        // Nếu bị kỷ luật, hoặc công tác < 6 tháng, hoặc < 11 tháng, hoặc không đạt điều kiện LĐTT -> không thể đăng ký
        // Nếu tự xếp loại Hoàn thành nhiệm vụ hoặc Không hoàn thành -> không thuộc diện đăng ký danh hiệu
        // Nếu tự xếp loại Hoàn thành tốt nhiệm vụ -> chỉ được đăng ký Lao động tiên tiến
        // Nếu tự xếp loại Hoàn thành xuất sắc nhiệm vụ -> có thể đăng ký Chiến sĩ thi đua cơ sở
        boolean canRegisterEmulation = !hasActiveDiscipline &&
                snapshot != null && snapshot.workingMonths() >= 11 &&
                ldttResult != null && ldttResult.eligible();

        boolean isRatingBelowGood = eval.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_NHIEM_VU
                || eval.getSelfRating() == AnnualEvaluationRating.KHONG_HOAN_THANH_NHIEM_VU;
        boolean isRatingGoodOnly = eval.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;

        List<String> rawTitles = (canRegisterEmulation && !isRatingBelowGood && request.getRegisteredTitles() != null)
                ? request.getRegisteredTitles()
                : List.of();

        List<String> finalTitles = rawTitles;
        if (isRatingGoodOnly) {
            finalTitles = rawTitles.stream()
                    .filter(t -> !t.contains("CSTDCS") && !t.contains("CSTĐCS"))
                    .collect(Collectors.toList());
        }

        try {
            eval.setRegisteredTitlesJson(objectMapper.writeValueAsString(finalTitles));
        } catch (Exception ignored) {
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

        // Chữ ký & báo cáo CSTĐCS
        if (request.getSignatureUrl() != null && !request.getSignatureUrl().isBlank()) {
            eval.setSignatureUrl(request.getSignatureUrl());
            eval.setSignedAt(new Date());
        } else if (eval.getSignatureUrl() == null && targetUser.getSignatureUrl() != null) {
            eval.setSignatureUrl(targetUser.getSignatureUrl());
            eval.setSignedAt(new Date());
        }
        if (request.getCstdcsReportJson() != null) {
            eval.setCstdcsReportJson(request.getCstdcsReportJson());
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
                    .dutyAssessment(r.getDutyAssessment())
                    .leadershipAssessment(r.getLeadershipAssessment())
                    .weaknesses(r.getWeaknesses())
                    .suggestedRating(r.getSuggestedRating())
                    .signatureUrl(r.getSignatureUrl())
                    .reviewedAt(r.getReviewedAt())
                    .build();
        }

        // Tính toán thông tin điều kiện bình xét thi đua & kỷ luật cho DTO
        Integer workingMonths = 12;
        Boolean isUnderSixMonths = false;
        Boolean hasActiveDiscipline = false;
        String activeDisciplineReason = null;
        Boolean isEligibleForEmulation = true;
        String emulationIneligibleReason = null;
        Long countA = 0L;
        Long countB = 0L;
        Long countC = 0L;
        Long countD = 0L;

        if (period != null && targetUser != null && eligibilityService != null) {
            try {
                PersonalEvaluationSnapshot snapshot = eligibilityService.buildPersonalSnapshot(targetUser.getId(), period.getId());
                EligibilityResult ldttResult = eligibilityService.evaluatePersonalLdtt(targetUser.getId(), period.getId());

                if (snapshot != null) {
                    workingMonths = snapshot.workingMonths();
                    isUnderSixMonths = workingMonths < 6;

                    if (snapshot.maxDisciplineSeverity() != null && snapshot.maxDisciplineSeverity().isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND)) {
                        hasActiveDiscipline = true;
                        if (disciplineRecordRepository != null) {
                            LocalDate start = period.getStartDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                            LocalDate end = period.getEndDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                            List<DisciplineRecord> dRecords = disciplineRecordRepository.findActiveDisciplinesInPeriod(targetUser.getId(), start, end);
                            if (!dRecords.isEmpty()) {
                                DisciplineRecord dr = dRecords.get(0);
                                activeDisciplineReason = String.format("QĐ số %s: Kỷ luật %s (%s)",
                                        dr.getDecisionNumber(), dr.getDisciplineLevel(), dr.getReason());
                            }
                        }
                        if (activeDisciplineReason == null) {
                            activeDisciplineReason = "Có quyết định kỷ luật (" + snapshot.maxDisciplineSeverity().name() + ") trong năm học";
                        }
                    }

                    if (snapshot.monthlyRatings() != null) {
                        countA = snapshot.monthlyRatings().stream().filter(g -> g == MonthlyRatingGrade.A).count();
                        countB = snapshot.monthlyRatings().stream().filter(g -> g == MonthlyRatingGrade.B).count();
                        countC = snapshot.monthlyRatings().stream().filter(g -> g == MonthlyRatingGrade.C).count();
                        countD = snapshot.monthlyRatings().stream().filter(g -> g == MonthlyRatingGrade.D).count();
                    }

                    isEligibleForEmulation = !hasActiveDiscipline && workingMonths >= 11 && ldttResult != null && ldttResult.eligible();
                    if (!isEligibleForEmulation) {
                        if (isUnderSixMonths) {
                            emulationIneligibleReason = "Thời gian công tác trong năm học dưới 6 tháng (" + workingMonths + " tháng)";
                        } else if (hasActiveDiscipline) {
                            emulationIneligibleReason = activeDisciplineReason != null ? activeDisciplineReason : "Cá nhân có quyết định kỷ luật trong năm học";
                        } else if (workingMonths < 11) {
                            emulationIneligibleReason = "Thời gian công tác chưa đủ 11 tháng (" + workingMonths + "/11 tháng)";
                        } else if (ldttResult != null && !ldttResult.eligible()) {
                            emulationIneligibleReason = String.join("; ", ldttResult.failedReasons());
                        } else {
                            emulationIneligibleReason = "Chưa đủ điều kiện xét tặng danh hiệu thi đua";
                        }
                    }
                }
            } catch (Exception ex) {
                log.warn("Không thể tính toán điều kiện thi đua cho user {}: {}", targetUser.getId(), ex.getMessage());
            }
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
                .unitRating(eval.getUnitRating())
                .unitRatingNote(eval.getUnitRatingNote())
                .signatureUrl(eval.getSignatureUrl())
                .signedAt(eval.getSignedAt())
                .cstdcsReportJson(eval.getCstdcsReportJson())
                .submittedAt(eval.getSubmittedAt())
                .createdAt(eval.getCreatedAt())
                .updatedAt(eval.getUpdatedAt())
                .partyCellReview(partyReviewDto)
                .workingMonths(workingMonths)
                .ratedMonths(countRatedMonths(eval.getUserId(), period != null ? period.getId() : null))
                .isUnderSixMonths(isUnderSixMonths)
                .hasActiveDiscipline(hasActiveDiscipline)
                .activeDisciplineReason(activeDisciplineReason)
                .isEligibleForEmulation(isEligibleForEmulation)
                .emulationIneligibleReason(emulationIneligibleReason)
                .countMonthsA(countA)
                .countMonthsB(countB)
                .countMonthsC(countC)
                .countMonthsD(countD)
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
