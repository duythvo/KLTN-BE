package fit.iuh.evaluation.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.ApproveBatchResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingItemDto;
import fit.iuh.evaluation.policy.DossierWindowPolicy;
import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationActionLog;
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
import fit.iuh.evaluation.storage.EvaluationFileStorage;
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
    org.springframework.context.ApplicationEventPublisher eventPublisher;
    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;
    fit.iuh.evaluation.repository.EvaluationActionLogRepository actionLogRepository;
    ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Số tháng đã có kết quả bình xét (chỉ để hiển thị). Theo NĐ 90 / CV 882 mọi viên chức đều được kê khai
     * bản tự kiểm điểm dù chưa đủ 12 tháng; điều kiện danh hiệu do Eligibility Engine quyết định.
     */
    private int countRatedMonths(String userId, String periodId) {
        if (userId == null || periodId == null) return 0;
        return (int) monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc(userId, periodId).stream()
                .map(r -> r.getYear() + "-" + r.getMonth()).distinct().count();
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto getMyEvaluation(String periodId, String actorPersonalId) {
        User user = getUserByPersonalId(actorPersonalId);
        EvaluationPeriod period = getPeriodById(periodId);
        // đợt đang mở: người không thuộc diện kê khai (vd Bí thư chi bộ) không mở được hồ sơ — kể cả hồ sơ cũ không còn được tính;
        // đợt đã đóng vẫn xem lại được (lịch sử)
        if (period.getStatus() == PeriodStatus.OPEN) requireEvaluatedStaff(user);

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

        // Chỉ tạo hồ sơ nháp khi đợt đang mở và người dùng thuộc diện đánh giá (không sinh hồ sơ rác ở đợt nháp / đã đóng,
        // không tạo hồ sơ cho tài khoản hệ thống)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá chưa mở hoặc đã đóng — bạn không có hồ sơ trong đợt này.");
        }
        requireEvaluatedStaff(user);

        // Biểu mẫu để trống: người kê khai tự chọn Mẫu 01 (viên chức) / Mẫu 02 (người lao động) — bắt buộc khi nộp
        PersonalEvaluation draft = PersonalEvaluation.builder()
                .period(period)
                .userId(user.getId())
                .formType(null)
                .cstdcsReportJson(previousProfile(user.getId()))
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
        requireProxyPermission(actor, targetUser);
        requireEvaluatedStaff(targetUser);

        PersonalEvaluation evaluation = evaluationRepository
                .findByPeriodIdAndUserId(period.getId(), targetUser.getId())
                .orElseGet(() -> PersonalEvaluation.builder()
                        .period(period)
                        .userId(targetUser.getId())
                        .status(PersonalEvaluationStatus.DRAFT)
                        .createdBy(actorPersonalId)
                        .build());

        // Nháp: sửa đến hạn cá nhân; bị trả về: sửa đến hạn duyệt hồ sơ (chốt danh sách bình xét)
        requireEditable(period, evaluation.getStatus());

        updateEvaluationFields(evaluation, request, actor, targetUser, false);
        evaluation.setUpdatedBy(actorPersonalId);
        PersonalEvaluation saved = evaluationRepository.save(evaluation);

        return toResponseDtoFast(saved, targetUser, null);
    }

    /**
     * deploy_v6 (2026-11-25): bỏ bước trưởng đơn vị duyệt — nộp là vào danh sách bình xét; người quản lý là Đảng viên
     * vào danh sách khi chi bộ nhận xét xong. Bỏ trả về. Bật lại bước duyệt / trả về: false.
     */
    public static final boolean AUTO_APPROVE = true;

    /** Ô nhập tự sinh từ mẫu V3 (field injection để không đổi constructor dùng trong test). */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.EesInputFieldService inputFieldService;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.template.SupplementService supplementService;

    private static final com.fasterxml.jackson.databind.ObjectMapper EXTRA_JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    @SuppressWarnings("unchecked")
    private static java.util.Map<String, Object> extraValues(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return EXTRA_JSON.readValue(json, java.util.Map.class);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto submitEvaluation(PersonalEvaluationRequestDto request, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        EvaluationPeriod period = getPeriodById(request.getPeriodId());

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
        requireProxyPermission(actor, targetUser);
        requireEvaluatedStaff(targetUser);

        PersonalEvaluation evaluation = evaluationRepository
                .findByPeriodIdAndUserId(period.getId(), targetUser.getId())
                .orElseGet(() -> PersonalEvaluation.builder()
                        .period(period)
                        .userId(targetUser.getId())
                        .createdBy(actorPersonalId)
                        .build());

        // Nháp: nộp đến hạn cá nhân; bị trả về: nộp lại đến hạn duyệt hồ sơ
        requireEditable(period, evaluation.getStatus());

        updateEvaluationFields(evaluation, request, actor, targetUser, true);

        // Chữ ký bắt buộc khi nộp (nộp hộ: bản scan chữ ký của cán bộ đã kiểm tra ở trên)
        if (!isProxy && (evaluation.getSignatureUrl() == null || evaluation.getSignatureUrl().isBlank())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ phải có chữ ký trước khi nộp — dùng chữ ký Profile hoặc ký mới.");
        }
        boolean resubmit = evaluation.getStatus() == PersonalEvaluationStatus.RETURNED;

        evaluation.setStatus(PersonalEvaluationStatus.SUBMITTED);
        evaluation.setSubmittedAt(new Date());
        evaluation.setReturnReason(null); // Xóa lý do trả về nếu nộp lại
        // Nộp lại sau khi bị trả về: phải được duyệt lại (Đảng viên: chi bộ xác nhận lại nhận xét trước)
        evaluation.setApprovedAt(null);
        evaluation.setApprovedBy(null);
        evaluation.setUpdatedBy(actorPersonalId);
        boolean autoListed = AUTO_APPROVE && !fit.iuh.evaluation.policy.EvaluationAccessPolicy.needsPartyReview(evaluation);
        if (autoListed) markApproved(evaluation, actorPersonalId);

        PersonalEvaluation saved = evaluationRepository.save(evaluation);
        logAction(saved, resubmit ? EvaluationActionLog.Action.RESUBMITTED : EvaluationActionLog.Action.SUBMITTED, actor,
                isProxy ? "Nộp hộ cho " + targetUser.getFullName() : null);
        if (autoListed) logAction(saved, EvaluationActionLog.Action.APPROVED, actor, "Tự vào danh sách bình xét khi nộp");

        String periodName = saved.getPeriod() != null ? " — " + saved.getPeriod().getName() : "";
        if (isProxy) {
            notify(fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(targetUser.getId()), "DOSSIER_PROXY_SUBMITTED", "Hồ sơ tự đánh giá đã được nộp hộ" + periodName,
                    actor.getFullName() + " đã nộp hộ hồ sơ tự đánh giá của bạn. Bạn có thể xem lại nội dung đã nộp.",
                    "/evaluation/my-dossier", null));
        }
        // Nộp lần đầu: người duyệt nhận bản tổng hợp hằng ngày (NotificationScheduler); nộp lại sau khi bị trả về thì báo ngay.
        if (resubmit) {
            String title = "Hồ sơ nộp lại chờ xử lý: " + targetUser.getFullName();
            String content = targetUser.getFullName() + " đã sửa và nộp lại hồ sơ bị trả về" + periodName + ".";
            if (fit.iuh.evaluation.policy.EvaluationAccessPolicy.needsPartyReview(saved) && saved.getPartyCellId() != null) {
                notify(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.PARTY_REVIEWERS, saved.getPartyCellId(), "DOSSIER_PENDING_REVIEW", title,
                        content + " Chi bộ cần xác nhận lại nhận xét (Mẫu 03).", "/party/evaluation-reviews", null));
            } else if (targetUser.getDepartment() != null) {
                notify(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.UNIT_APPROVERS, targetUser.getDepartment().getId(), "DOSSIER_PENDING_REVIEW", title,
                        content + " Hồ sơ cần được duyệt lại.", "/unit/staff-evaluations", null));
            }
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
        // Chủ hồ sơ, toàn trường / hội đồng trường, lãnh đạo cùng đơn vị, chi bộ của cán bộ (chỉ quản lý là Đảng viên)
        User actor = getUserByPersonalId(actorPersonalId);
        if (!access.canViewEvaluation(actor, eval, targetUser)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không có quyền xem hồ sơ này.");
        }
        return withActorFlags(toResponseDto(eval, targetUser), eval, actor, targetUser);
    }

    /** Nộp hộ cho cán bộ bất kỳ (khớp UNIT_MANAGERS của trang /unit/proxy-evaluation). */
    private static final java.util.Set<String> PROXY_SCHOOL_ROLES = java.util.Set.of("ROLE_ADMIN", "ROLE_QUAN_TRI_VIEN_HE_THONG");
    /** Nộp hộ cho cán bộ cùng đơn vị. */
    private static final java.util.Set<String> PROXY_UNIT_ROLES = java.util.Set.of(
            "ROLE_TRUONG_KHOA", "ROLE_TRUONG_DON_VI", "ROLE_QUAN_TRI_VIEN_KHOA", "ROLE_THU_KY");

    private static boolean actorHasAny(java.util.Set<String> roles) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }

    /**
     * Chặn lưu / nộp hồ sơ thay người khác khi không có quyền: quản trị nộp hộ bất kỳ ai;
     * lãnh đạo / thư ký / QTV Khoa chỉ nộp hộ cán bộ cùng đơn vị.
     */
    private static void requireProxyPermission(User actor, User target) {
        if (actor.getId().equals(target.getId())) return;
        if (actorHasAny(PROXY_SCHOOL_ROLES)) return;
        String actorDept = actor.getDepartment() != null ? actor.getDepartment().getId() : null;
        String targetDept = target.getDepartment() != null ? target.getDepartment().getId() : null;
        if (actorHasAny(PROXY_UNIT_ROLES) && actorDept != null && actorDept.equals(targetDept)) return;
        throw new AppException(ErrorCode.UNAUTHORIZED, "Không có quyền nộp hộ hồ sơ của cán bộ này (chỉ lãnh đạo / thư ký đơn vị của cán bộ).");
    }

    @Override
    @Transactional(readOnly = true)
    public String getProxySignatureKey(String evaluationId, String actorPersonalId) {
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ tự đánh giá không tồn tại"));
        User actor = getUserByPersonalId(actorPersonalId);
        boolean owner = actor.getId().equals(eval.getUserId());
        boolean proxy = actor.getId().equals(eval.getProxyUserId());
        if (!owner && !proxy) {
            User target = userRepository.findById(eval.getUserId()).orElse(null);
            if (target == null || !access.canViewEvaluation(actor, eval, target)) throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        String key = eval.getProxySignatureScanUrl();
        if (!EvaluationFileStorage.isProxySignatureKey(key)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không có bản scan chữ ký lưu trên hệ thống.");
        }
        return key;
    }

    @Override
    @Transactional
    public PartyCellReviewResponseDto submitPartyCellReview(PartyCellReviewRequestDto request, String reviewerPersonalId) {
        User reviewer = getUserByPersonalId(reviewerPersonalId);
        PersonalEvaluation eval = evaluationRepository.findById(request.getEvaluationId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));

        // Mẫu 03: chỉ viên chức quản lý là Đảng viên, đúng chi bộ của người nhận xét, không tự nhận xét
        String scope = access.partyReviewBlock(reviewer, eval);
        if (scope != null) throw new AppException(ErrorCode.INVALID_REQUEST, scope);
        String lock = DossierWindowPolicy.reviewLockReason(eval.getPeriod(), new Date());
        if (lock != null) throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, lock);
        boolean listedByReview = AUTO_APPROVE && eval.getStatus() == PersonalEvaluationStatus.UNIT_APPROVED;
        if (eval.getStatus() == null || !eval.getStatus().isAwaitingApproval() && !listedByReview) {
            throw new AppException(ErrorCode.INVALID_REQUEST, eval.getStatus() == PersonalEvaluationStatus.UNIT_APPROVED
                    ? "Hồ sơ đã được đơn vị duyệt, không thể sửa nhận xét chi bộ."
                    : "Chỉ nhận xét được hồ sơ cán bộ đã nộp.");
        }

        if (supplementService != null && eval.getPeriod() != null)
            supplementService.requireComplete(eval.getPeriod().getId(), fit.iuh.evaluation.template.SupplementValue.OwnerType.PARTY, eval.getId());

        PartyCellReview review = partyReviewRepository.findByEvaluation_Id(eval.getId())
                .orElseGet(() -> PartyCellReview.builder()
                        .evaluation(eval)
                        .partyCellId(eval.getPartyCellId() != null ? eval.getPartyCellId() : "DEFAULT")
                        .build());

        review.setReviewerId(reviewer.getId());
        // Mẫu 03: không được trống ô nào (4 mục con mục 1.1, nhiệm vụ, năng lực lãnh đạo, khuyết điểm)
        java.util.Set<String> present03 = inputFieldService == null || eval.getPeriod() == null ? null
                : inputFieldService.presentBinds("MAU_03", eval.getPeriod().getId());
        java.util.Map<String, String> m03 = new java.util.LinkedHashMap<>();
        m03.put("politicalIdeology", request.getPoliticalIdeology()); m03.put("ethicsLifestyle", request.getEthicsLifestyle());
        m03.put("disciplineAwareness", request.getDisciplineAwareness()); m03.put("workStyle", request.getWorkStyle());
        m03.put("dutyAssessment", request.getDutyAssessment()); m03.put("leadershipAssessment", request.getLeadershipAssessment());
        m03.put("weaknesses", request.getWeaknesses());
        if (m03.entrySet().stream().anyMatch(e -> (present03 == null || present03.contains(e.getKey())) && (e.getValue() == null || e.getValue().isBlank()))) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Nhận xét chi bộ (Mẫu 03) phải điền đủ: 4 mục của mục 1.1 (tư tưởng chính trị; phẩm chất đạo đức, lối sống; ý thức tổ chức kỷ luật; "
                            + "tác phong, lề lối làm việc), kết quả thực hiện nhiệm vụ, năng lực lãnh đạo / quản lý và khuyết điểm.");
        }
        review.setPoliticalIdeology(trimOrEmpty(request.getPoliticalIdeology()));
        review.setEthicsLifestyle(trimOrEmpty(request.getEthicsLifestyle()));
        review.setDisciplineAwareness(trimOrEmpty(request.getDisciplineAwareness()));
        review.setWorkStyle(trimOrEmpty(request.getWorkStyle()));
        if (request.getExtraValues() != null) {
            try {
                review.setExtraValuesJson(EXTRA_JSON.writeValueAsString(request.getExtraValues()));
            } catch (Exception e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin bổ sung không hợp lệ.");
            }
        }
        review.setPoliticalMoralAssessment(String.join("\n",
                "- Về tư tưởng chính trị: " + review.getPoliticalIdeology(),
                "- Về phẩm chất đạo đức, lối sống: " + review.getEthicsLifestyle(),
                "- Về ý thức tổ chức kỷ luật: " + review.getDisciplineAwareness(),
                "- Tác phong, lề lối làm việc: " + review.getWorkStyle()));
        review.setDutyAssessment(request.getDutyAssessment());
        review.setLeadershipAssessment(request.getLeadershipAssessment());
        review.setWeaknesses(request.getWeaknesses());
        if (request.getSignatureUrl() != null && !request.getSignatureUrl().isBlank()) {
            fit.iuh.shared.util.SignatureImages.requireValidOrKnown(request.getSignatureUrl(),
                    review.getSignatureUrl(), reviewer.getSignatureUrl());
            review.setSignatureUrl(request.getSignatureUrl());
        }
        if (review.getSignatureUrl() == null || review.getSignatureUrl().isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nhận xét chi bộ phải có chữ ký của người nhận xét.");
        }
        review.setReviewedAt(new Date());

        PartyCellReview savedReview = partyReviewRepository.save(review);

        // Chuyển trạng thái hồ sơ cá nhân sang PARTY_REVIEWED (bỏ bước duyệt: vào thẳng danh sách bình xét)
        eval.setStatus(PersonalEvaluationStatus.PARTY_REVIEWED);
        if (AUTO_APPROVE) markApproved(eval, reviewerPersonalId);
        evaluationRepository.save(eval);
        logAction(eval, EvaluationActionLog.Action.PARTY_REVIEWED, reviewer, null);
        if (AUTO_APPROVE && !listedByReview) logAction(eval, EvaluationActionLog.Action.APPROVED, reviewer, "Tự vào danh sách bình xét sau nhận xét chi bộ");
        userRepository.findById(eval.getUserId()).ifPresent(owner -> {
            String periodName = eval.getPeriod() != null ? " — " + eval.getPeriod().getName() : "";
            notify(fit.iuh.evaluation.event.NotifyEvent.toUsers(List.of(owner.getId()), "PARTY_REVIEWED", "Chi bộ đã nhận xét hồ sơ của bạn" + periodName,
                    AUTO_APPROVE ? "Chi bộ đã gửi nhận xét (Mẫu 03). Hồ sơ đã vào danh sách bình xét của đơn vị."
                            : "Chi bộ đã gửi nhận xét (Mẫu 03). Hồ sơ chuyển sang chờ trưởng đơn vị duyệt.", "/evaluation/my-dossier", null));
            if (!AUTO_APPROVE && owner.getDepartment() != null) {
                notify(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.UNIT_APPROVERS, owner.getDepartment().getId(), "PARTY_REVIEWED",
                        "Hồ sơ đã có nhận xét chi bộ: " + owner.getFullName(),
                        "Hồ sơ của " + owner.getFullName() + " đã có nhận xét chi bộ, có thể duyệt" + periodName + ".",
                        "/unit/staff-evaluations", null));
            }
        });


        return PartyCellReviewResponseDto.builder()
                .id(savedReview.getId())
                .evaluationId(eval.getId())
                .partyCellId(savedReview.getPartyCellId())
                .reviewerId(reviewer.getId())
                .reviewerName(reviewer.getFullName())
                .politicalMoralAssessment(savedReview.getPoliticalMoralAssessment())
                    .politicalIdeology(savedReview.getPoliticalIdeology())
                    .ethicsLifestyle(savedReview.getEthicsLifestyle())
                    .disciplineAwareness(savedReview.getDisciplineAwareness())
                    .workStyle(savedReview.getWorkStyle())
                .dutyAssessment(savedReview.getDutyAssessment())
                .leadershipAssessment(savedReview.getLeadershipAssessment())
                .weaknesses(savedReview.getWeaknesses())
                .extraValues(extraValues(savedReview.getExtraValuesJson()))
                .signatureUrl(savedReview.getSignatureUrl())
                .reviewedAt(savedReview.getReviewedAt())
                .build();
    }

    @Override
    @Transactional
    public PersonalEvaluationResponseDto returnEvaluation(String evaluationId, String reason, String actorPersonalId) {
        if (AUTO_APPROVE) throw new AppException(ErrorCode.INVALID_REQUEST, "Quy trình hiện tại không trả về hồ sơ — hồ sơ đã nộp vào thẳng danh sách bình xét.");
        reason = reason == null ? "" : reason.trim();
        if (reason.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lý do trả về.");
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));
        User actor = getUserByPersonalId(actorPersonalId);
        User owner = userRepository.findById(eval.getUserId()).orElse(null);
        String scope = access.returnBlock(actor, eval, owner);
        if (scope != null) throw new AppException(ErrorCode.UNAUTHORIZED, scope);

        // Sau hạn duyệt, danh sách bình xét đã chốt: không trả về nữa (cán bộ không còn thời gian nộp lại)
        String lock = DossierWindowPolicy.reviewLockReason(eval.getPeriod(), new Date());
        if (lock != null) throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, lock);
        if (!isReturnableStatus(eval.getStatus())) {
            throw new AppException(ErrorCode.INVALID_REQUEST, eval.getStatus() == PersonalEvaluationStatus.RETURNED
                    ? "Hồ sơ đã bị trả về, đang chờ cán bộ nộp lại."
                    : "Chỉ trả về được hồ sơ đã nộp hoặc đã duyệt.");
        }

        eval.setStatus(PersonalEvaluationStatus.RETURNED);
        eval.setReturnReason(reason);
        eval.setApprovedAt(null);
        eval.setApprovedBy(null);
        eval.setUpdatedBy(actorPersonalId);
        PersonalEvaluation saved = evaluationRepository.save(eval);
        logAction(saved, EvaluationActionLog.Action.RETURNED, actor, reason);

        User targetUser = owner;
        // Thông báo cho cán bộ kèm lý do (gửi sau khi commit, xem NotificationEventListener)
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new fit.iuh.evaluation.event.DossierReturnedEvent(
                    saved.getId(), saved.getPeriod() != null ? saved.getPeriod().getId() : null, saved.getUserId(), reason));
        }
        return toResponseDto(saved, targetUser);
    }

    // ── Duyệt hồ sơ (trưởng đơn vị) ─────────────────────────────────────────

    @Override
    @Transactional
    public PersonalEvaluationResponseDto approveEvaluation(String evaluationId, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        PersonalEvaluation eval = evaluationRepository.findById(evaluationId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đánh giá không tồn tại"));
        User target = userRepository.findById(eval.getUserId()).orElse(null);

        String block = approveBlockReason(eval, new Date());
        if (block == null) block = access.approveBlock(actor, target);
        if (block != null) throw new AppException(ErrorCode.INVALID_REQUEST, block);

        markApproved(eval, actorPersonalId);
        PersonalEvaluation saved = evaluationRepository.save(eval);
        logAction(saved, EvaluationActionLog.Action.APPROVED, actor, selfApprovalNote(actor, target));
        publishApproved(saved.getPeriod(), List.of(saved.getUserId()));
        return withActorFlags(toResponseDto(saved, target), saved, actor, target);
    }

    @Override
    @Transactional
    public ApproveBatchResultDto approveEvaluations(List<String> evaluationIds, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        List<String> ids = evaluationIds == null ? List.of() : evaluationIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa chọn hồ sơ nào để duyệt.");

        List<PersonalEvaluation> evals = evaluationRepository.findAllById(ids);
        Map<String, User> users = userRepository.findAllById(evals.stream().map(PersonalEvaluation::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
        Date now = new Date();

        List<PersonalEvaluation> approved = new ArrayList<>();
        List<ApproveBatchResultDto.Skipped> skipped = new ArrayList<>();
        java.util.Set<String> found = new java.util.HashSet<>();
        for (PersonalEvaluation e : evals) {
            found.add(e.getId());
            User target = users.get(e.getUserId());
            String block = approveBlockReason(e, now);
            if (block == null) block = access.approveBlock(actor, target);
            if (block != null) {
                skipped.add(new ApproveBatchResultDto.Skipped(e.getId(), target != null ? target.getFullName() : null, block));
                continue;
            }
            markApproved(e, actorPersonalId);
            approved.add(e);
            logAction(e, EvaluationActionLog.Action.APPROVED, actor, selfApprovalNote(actor, target));
        }
        ids.stream().filter(id -> !found.contains(id))
                .forEach(id -> skipped.add(new ApproveBatchResultDto.Skipped(id, null, "Hồ sơ không tồn tại.")));

        evaluationRepository.saveAll(approved);
        approved.stream().collect(Collectors.groupingBy(e -> e.getPeriod() != null ? e.getPeriod().getId() : ""))
                .forEach((periodId, list) -> publishApproved(list.get(0).getPeriod(),
                        list.stream().map(PersonalEvaluation::getUserId).toList()));

        return ApproveBatchResultDto.builder()
                .approvedCount(approved.size())
                .approvedIds(approved.stream().map(PersonalEvaluation::getId).toList())
                .skipped(skipped)
                .build();
    }

    private static void markApproved(PersonalEvaluation e, String actorPersonalId) {
        e.setStatus(PersonalEvaluationStatus.UNIT_APPROVED);
        e.setApprovedAt(new Date());
        e.setApprovedBy(actorPersonalId);
        e.setUpdatedBy(actorPersonalId);
    }

    private void notify(fit.iuh.evaluation.event.NotifyEvent event) {
        if (eventPublisher != null) eventPublisher.publishEvent(event);
    }

    private void publishApproved(EvaluationPeriod period, List<String> userIds) {
        if (eventPublisher != null && !userIds.isEmpty()) {
            eventPublisher.publishEvent(new fit.iuh.evaluation.event.DossierApprovedEvent(
                    period != null ? period.getId() : null, userIds));
        }
    }

    /** Lý do chưa duyệt được hồ sơ; null nếu duyệt được. Viên chức quản lý là Đảng viên phải có nhận xét chi bộ trước (Mẫu 03). */
    static String approveBlockReason(PersonalEvaluation e, Date now) {
        String lock = DossierWindowPolicy.reviewLockReason(e.getPeriod(), now);
        if (lock != null) return lock;
        PersonalEvaluationStatus st = e.getStatus() != null ? e.getStatus() : PersonalEvaluationStatus.DRAFT;
        if (st == PersonalEvaluationStatus.DRAFT) return "Cán bộ chưa nộp hồ sơ.";
        if (st == PersonalEvaluationStatus.RETURNED) return "Hồ sơ đang bị trả về, chờ cán bộ nộp lại.";
        if (st.isApprovedForEmulation()) return "Hồ sơ đã được duyệt.";
        if (fit.iuh.evaluation.policy.EvaluationAccessPolicy.needsPartyReview(e) && st != PersonalEvaluationStatus.PARTY_REVIEWED) {
            return e.getPartyCellId() == null
                    ? "Cán bộ quản lý là Đảng viên nhưng chưa được gán chi bộ — liên hệ quản trị để cập nhật."
                    : "Chờ chi bộ nhận xét (viên chức quản lý là Đảng viên).";
        }
        return null;
    }

    private static boolean isReturnableStatus(PersonalEvaluationStatus st) {
        return st == PersonalEvaluationStatus.SUBMITTED || st == PersonalEvaluationStatus.PARTY_REVIEWED
                || st == PersonalEvaluationStatus.UNIT_APPROVED;
    }

    private void logAction(PersonalEvaluation e, EvaluationActionLog.Action action, User actor, String note) {
        if (actionLogRepository == null || e.getId() == null) return;
        actionLogRepository.save(EvaluationActionLog.builder()
                .evaluationId(e.getId()).action(action)
                .actorPersonalId(actor.getPersonalId()).actorName(actor.getFullName())
                .note(note == null || note.isBlank() ? null : note.trim())
                .createdAt(new Date()).build());
    }

    private static String selfApprovalNote(User actor, User owner) {
        return owner != null && actor.getId().equals(owner.getId()) ? "Trưởng đơn vị tự rà soát và duyệt hồ sơ của mình" : null;
    }

    /** Chỉ cán bộ thuộc diện đánh giá (đang hoạt động, không phải tài khoản hệ thống) mới có hồ sơ tự đánh giá. */
    private static void requireEvaluatedStaff(User u) {
        if (!u.isEvaluatedStaff()) {
            boolean secretary = u.getRoles() != null && u.getRoles().stream().anyMatch(r -> User.PARTY_SECRETARY_ROLE.equals(r.getName()));
            throw new AppException(ErrorCode.INVALID_REQUEST, secretary && u.isUnitMember()
                    ? "Bí thư chi bộ tạm thời không kê khai trong hệ thống (chưa có người nhận xét Mẫu 03 cho Bí thư)."
                    : "Tài khoản [" + u.getPersonalId()
                    + "] không thuộc diện đánh giá viên chức (tài khoản hệ thống, đã khóa, hoặc chỉ giữ vai trò cấp trường TC-HC / Hội đồng trường).");
        }
    }

    /**
     * Cờ duyệt / trả về theo NGƯỜI XEM: không tự duyệt / tự trả về hồ sơ của mình (trừ trưởng đơn vị) và chỉ thao tác
     * trong phạm vi của mình — giao diện chỉ hiện nút khi bấm được.
     */
    private PersonalEvaluationResponseDto withActorFlags(PersonalEvaluationResponseDto dto, PersonalEvaluation e, User actor, User owner) {
        if (Boolean.TRUE.equals(dto.getApprovable())) {
            String block = access.approveBlock(actor, owner);
            if (block != null) {
                dto.setApprovable(false);
                dto.setApproveBlockReason(block);
            }
        }
        if (Boolean.TRUE.equals(dto.getReturnable()) && access.returnBlock(actor, e, owner) != null) {
            dto.setReturnable(false);
        }
        return dto;
    }

    /** Chặn sửa / nộp khi đã quá mốc; quy tắc nằm ở DossierWindowPolicy. */
    private static void requireEditable(EvaluationPeriod period, PersonalEvaluationStatus status) {
        String reason = DossierWindowPolicy.editLockReason(period, status, new Date());
        if (reason == null) return;
        boolean deadline = period != null && period.getStatus() == PeriodStatus.OPEN
                && (status == null || status == PersonalEvaluationStatus.DRAFT || status == PersonalEvaluationStatus.RETURNED);
        throw new AppException(deadline ? ErrorCode.PERIOD_DEADLINE_EXCEEDED : ErrorCode.INVALID_REQUEST, reason);
    }

    /** Gắn cờ khóa / duyệt cho DTO (frontend chỉ đọc cờ, không tự tính hạn). */
    private static PersonalEvaluationResponseDto withWorkflowFlags(PersonalEvaluationResponseDto dto, PersonalEvaluation e) {
        Date now = new Date();
        EvaluationPeriod period = e.getPeriod();
        String editLock = DossierWindowPolicy.editLockReason(period, e.getStatus(), now);
        String approveBlock = approveBlockReason(e, now);
        dto.setEditable(editLock == null);
        dto.setEditLockReason(editLock);
        dto.setReviewDeadline(DossierWindowPolicy.reviewDeadline(period));
        dto.setApprovedAt(e.getApprovedAt());
        dto.setApprovable(approveBlock == null);
        dto.setApproveBlockReason(approveBlock);
        dto.setReturnable(isReturnableStatus(e.getStatus()) && DossierWindowPolicy.reviewLockReason(period, now) == null);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        if (!access.canViewDepartment(actor, departmentId) && !access.isMeetingSecretary(actor, periodId, departmentId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ xem được hồ sơ cán bộ thuộc đơn vị của mình.");
        }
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
                .map(e -> withActorFlags(toResponseDtoFast(e, userMap.get(e.getUserId()), reviewMap.get(e.getId())),
                        e, actor, userMap.get(e.getUserId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonalEvaluationResponseDto> getEvaluationsForPartyCell(String periodId, String partyCellId, String actorPersonalId) {
        User actor = getUserByPersonalId(actorPersonalId);
        boolean all = partyCellId == null || partyCellId.isBlank() || partyCellId.equalsIgnoreCase("ALL");
        List<PersonalEvaluation> evals;
        if (access.isSchool()) {
            // Quản trị / TC-HC: toàn trường hoặc một chi bộ cụ thể
            evals = all ? evaluationRepository.findByPeriodId(periodId)
                    : evaluationRepository.findByPeriodIdAndPartyCellId(periodId, partyCellId);
        } else {
            // Bí thư / chi ủy viên: chỉ chi bộ của mình (bỏ qua tham số trỏ tới chi bộ khác)
            java.util.Set<String> mine = access.partyCellsOf(actor);
            if (!all && mine.contains(partyCellId)) mine = java.util.Set.of(partyCellId);
            evals = mine.isEmpty() ? List.of() : evaluationRepository.findByPeriodIdAndPartyCellIdIn(periodId, mine);
        }

        // Mẫu 03: chỉ viên chức quản lý là Đảng viên, đã nộp
        List<PersonalEvaluation> partyEvals = evals.stream()
                .filter(fit.iuh.evaluation.policy.EvaluationAccessPolicy::needsPartyReview)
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
                .map(e -> withActorFlags(toResponseDtoFast(e, userMap.get(e.getUserId()), reviewMap.get(e.getId())),
                        e, actor, userMap.get(e.getUserId())))
                .toList();
    }

    private PersonalEvaluationResponseDto toResponseDtoFast(PersonalEvaluation eval, User targetUser, PartyCellReview review) {
        return withWorkflowFlags(buildFast(eval, targetUser, review), eval);
    }

    private PersonalEvaluationResponseDto buildFast(PersonalEvaluation eval, User targetUser, PartyCellReview review) {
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
                    .politicalIdeology(review.getPoliticalIdeology())
                    .ethicsLifestyle(review.getEthicsLifestyle())
                    .disciplineAwareness(review.getDisciplineAwareness())
                    .workStyle(review.getWorkStyle())
                    .dutyAssessment(review.getDutyAssessment())
                    .leadershipAssessment(review.getLeadershipAssessment())
                    .weaknesses(review.getWeaknesses())
                    .extraValues(extraValues(review.getExtraValuesJson()))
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
                .leaderComment(eval.getLeaderComment())
                .schoolRating(eval.getSchoolRating()).schoolComment(eval.getSchoolComment()).schoolRatingNote(eval.getSchoolRatingNote())
                .signatureUrl(eval.getSignatureUrl())
                .leaderSignatureUrl(eval.getLeaderSignatureUrl())
                .leaderSignerName(eval.getLeaderSignerName())
                .signedAt(eval.getSignedAt())
                .submittedAt(eval.getSubmittedAt())
                .cstdcsReportJson(eval.getCstdcsReportJson())
                .extraValues(extraValues(eval.getExtraValuesJson()))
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

    /**
     * @param submitting true khi nộp chính thức: đăng ký danh hiệu không đạt chuẩn CV 882 sẽ bị từ chối kèm lý do;
     *                   false khi lưu nháp: danh hiệu không đạt được loại bỏ khỏi danh sách đăng ký.
     */
    private void updateEvaluationFields(PersonalEvaluation eval, PersonalEvaluationRequestDto request, User actor, User targetUser,
                                        boolean submitting) {
        EvaluationFormType requestedForm = request.getFormType();
        if (requestedForm == EvaluationFormType.MAU_02_VIEN_CHUC) {
            requestedForm = EvaluationFormType.MAU_01_VIEN_CHUC;
        } else if (requestedForm == EvaluationFormType.MAU_06_NGUOI_LAO_DONG) {
            requestedForm = EvaluationFormType.MAU_02_NGUOI_LAO_DONG;
        }
        AnnualEvaluationRating requestedRating = request.getSelfRating() != null
                ? request.getSelfRating() : AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;

        // 1. Thẩm định điều kiện thi đua theo mức tự xếp loại đang khai trên form (Data Integrity Layer)
        PersonalEligibilitySummaryDto eligibility = null;
        try {
            if (eval.getPeriod() != null && targetUser != null && eligibilityService != null) {
                eligibility = eligibilityService.evaluatePersonalEligibility(
                        targetUser.getId(), eval.getPeriod().getId(), requestedRating);
            }
        } catch (Exception ex) {
            log.warn("Không thể tra cứu điều kiện thẩm định cho user {}: {}", targetUser != null ? targetUser.getId() : null, ex.getMessage());
        }
        PersonalEvaluationSnapshot snapshot = eligibility != null ? eligibility.getSnapshot() : null;

        boolean hasActiveDiscipline = snapshot != null && snapshot.maxDisciplineSeverity() != null &&
                snapshot.maxDisciplineSeverity().isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND);

        // Chặn: Bị kỷ luật thì KHÔNG được tự xếp loại "Hoàn thành xuất sắc nhiệm vụ"
        if (hasActiveDiscipline && request.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Cán bộ có quyết định kỷ luật trong năm học (" + snapshot.maxDisciplineSeverity().name() +
                    ") không được tự xếp loại Hoàn thành xuất sắc nhiệm vụ");
        }

        if (requestedForm != null) eval.setFormType(requestedForm);
        eval.setSelfRating(requestedRating);
        eval.setStrengths(request.getStrengths());
        eval.setWeaknesses(request.getWeaknesses());
        eval.setRemedies(request.getRemedies());
        eval.setCriteriaScoresJson(request.getCriteriaScoresJson());

        // Phân loại đảng viên / quản lý từ targetUser
        eval.setIsManager(Boolean.TRUE.equals(targetUser.getIsManager()));
        eval.setIsPartyMember(Boolean.TRUE.equals(targetUser.getIsPartyMember()));
        eval.setPartyCellId(targetUser.getPartyCellId());

        // Đăng ký danh hiệu thi đua theo Eligibility Engine (CV 882). Tháng 7 chưa có điểm đã được tạm tính A, nên khi NỘP
        // danh hiệu phải ĐẠT hẳn: còn tháng T8 → T6 chưa có điểm (PENDING_DATA) thì không được đăng ký (quyết định 2026-11-21).
        // Lưu nháp vẫn giữ danh hiệu chờ dữ liệu để cán bộ không phải chọn lại khi điểm được ban hành.
        List<String> requestedTitles = request.getRegisteredTitles() != null ? request.getRegisteredTitles() : List.of();
        List<String> finalTitles = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        for (String title : requestedTitles) {
            EligibilityResult result = resultForTitle(eligibility, title);
            boolean accepted = result != null && (submitting ? result.eligible() : !result.isIneligible());
            if (accepted) {
                finalTitles.add(title);
            } else {
                String name = isCstdcsTitle(title) ? "Chiến sĩ thi đua cơ sở" : "Lao động tiên tiến";
                List<String> reasons = result == null ? List.of("không tra cứu được dữ liệu thẩm định")
                        : !result.failedReasons().isEmpty() ? result.failedReasons() : result.pendingReasons();
                rejected.add(name + ": " + String.join("; ", reasons));
            }
        }
        if (submitting && !rejected.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Không đủ điều kiện đăng ký danh hiệu — " + String.join(" | ", rejected));
        }

        if (submitting) {
            List<String> missing = missingDeclarationFields(eval, request);
            if (!missing.isEmpty())
                throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa điền đủ mẫu kê khai. Còn thiếu: " + String.join(", ", missing));
        }

        // CV 882 tr.6 & tr.11: hồ sơ CSTĐCS bắt buộc có Báo cáo thành tích (mẫu số 6). Sáng kiến lấy từ hệ thống Sáng kiến
        // (engine đã kiểm có sáng kiến được công nhận khi xét theo nhánh sáng kiến) — không bắt người kê khai nhập.
        boolean registersCstdcs = finalTitles.stream().anyMatch(PersonalEvaluationServiceImpl::isCstdcsTitle);
        String cstdcsReport = request.getCstdcsReportJson() != null ? request.getCstdcsReportJson() : eval.getCstdcsReportJson();
        if (submitting && registersCstdcs) {
            List<String> missing = missingCstdcsReportFields(cstdcsReport, eval.getPeriod() == null ? null : eval.getPeriod().getId());
            if (!missing.isEmpty()) {
                throw new AppException(ErrorCode.INVALID_REQUEST,
                        "Đăng ký Chiến sĩ thi đua cơ sở bắt buộc điền Báo cáo thành tích (mẫu số 6) (CV 882 tr.6). Còn thiếu: "
                                + String.join(", ", missing));
            }
        }

        try {
            eval.setRegisteredTitlesJson(objectMapper.writeValueAsString(finalTitles));
        } catch (Exception ignored) {
        }

        // Nhập hộ: bản scan chữ ký phải là object key do API tải lên cấp (không nhận URL tự do)
        if (Boolean.TRUE.equals(request.getIsProxy())) {
            String scanKey = request.getProxySignatureScanUrl() != null ? request.getProxySignatureScanUrl().trim() : null;
            if (scanKey != null && !scanKey.isEmpty() && !EvaluationFileStorage.isProxySignatureKey(scanKey)) {
                throw new AppException(ErrorCode.INVALID_REQUEST,
                        "Bản scan chữ ký phải được tải lên qua hệ thống (PDF, JPG hoặc PNG), không nhập đường dẫn.");
            }
            eval.setIsProxy(true);
            eval.setProxyUserId(actor.getId());
            eval.setProxySignatureScanUrl(scanKey == null || scanKey.isEmpty() ? null : scanKey);
        } else {
            eval.setIsProxy(false);
            eval.setProxyUserId(null);
            eval.setProxySignatureScanUrl(null);
        }

        // Chữ ký: người ký tự chọn "Dùng chữ ký Profile" hoặc "Ký mới" trên giao diện — không tự chép chữ ký Profile.
        // Biểu mẫu giữ bản sao chữ ký riêng: đổi chữ ký Profile sau này không làm đổi hồ sơ đã ký.
        if (request.getSignatureUrl() != null && !request.getSignatureUrl().isBlank()) {
            fit.iuh.shared.util.SignatureImages.requireValidOrKnown(request.getSignatureUrl(),
                    eval.getSignatureUrl(), actor.getSignatureUrl(), targetUser.getSignatureUrl());
            if (!request.getSignatureUrl().equals(eval.getSignatureUrl())) {
                eval.setSignatureUrl(request.getSignatureUrl());
                eval.setSignedAt(new Date());
            }
        }
        if (request.getCstdcsReportJson() != null) {
            eval.setCstdcsReportJson(request.getCstdcsReportJson());
        }
        if (request.getExtraValues() != null) {
            try {
                eval.setExtraValuesJson(EXTRA_JSON.writeValueAsString(request.getExtraValues()));
            } catch (Exception e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin bổ sung không hợp lệ.");
            }
        }
        // nộp: ô bắt buộc của "Thông tin bổ sung" (theo mẫu Mẫu 01 / 02 của đợt) phải có giá trị hợp lệ
        if (submitting && inputFieldService != null && eval.getFormType() != null && eval.getPeriod() != null) {
            String code = eval.getFormType() == EvaluationFormType.MAU_02_NGUOI_LAO_DONG ? "MAU_02" : "MAU_01";
            inputFieldService.requireValid(code, eval.getPeriod().getId(), extraValues(eval.getExtraValuesJson()));
        }
        if (submitting && supplementService != null && eval.getPeriod() != null)
            supplementService.requireComplete(eval.getPeriod().getId(), fit.iuh.evaluation.template.SupplementValue.OwnerType.PERSON, eval.getId());
    }

    private static boolean isCstdcsTitle(String title) {
        return title != null && (title.contains("CSTDCS") || title.contains("CSTĐCS"));
    }

    /** Các mục bắt buộc của Mẫu 6 theo bản gốc (các dòng "nếu có" không bắt buộc). */
    private static final List<String[]> CSTDCS_REQUIRED_FIELDS = List.of(
            new String[]{"birthDate", "Ngày sinh"}, new String[]{"gender", "Giới tính"},
            new String[]{"ethnicity", "Dân tộc"}, new String[]{"religion", "Tôn giáo"}, new String[]{"homeTown", "Quê quán"},
            new String[]{"residence", "Nơi thường trú"}, new String[]{"position", "Chức vụ (Đảng, chính quyền, đoàn thể)"},
            new String[]{"duties", "Quyền hạn, nhiệm vụ được giao"}, new String[]{"results", "Thành tích đã đạt được của cá nhân"});

    /** Lý lịch Mẫu 6 lấy lại từ hồ sơ gần nhất của người này (năm sau không phải nhập lại). */
    private static final List<String> PROFILE_KEYS = List.of("birthDate", "gender", "ethnicity", "religion", "homeTown",
            "residence", "position", "educationLevel", "degree");

    private String previousProfile(String userId) {
        try {
            for (PersonalEvaluation e : evaluationRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
                if (e.getCstdcsReportJson() == null || e.getCstdcsReportJson().isBlank()) continue;
                com.fasterxml.jackson.databind.JsonNode old = objectMapper.readTree(e.getCstdcsReportJson());
                var copy = objectMapper.createObjectNode();
                for (String k : PROFILE_KEYS) if (!old.path(k).asText("").isBlank()) copy.put(k, old.path(k).asText());
                return copy.isEmpty() ? null : objectMapper.writeValueAsString(copy);
            }
        } catch (Exception ex) {
            log.warn("Không đọc được lý lịch Mẫu 6 cũ của {}: {}", userId, ex.getMessage());
        }
        return null;
    }

    /** Mẫu 01/02: không được để trống trường nào khi nộp (người quản lý dùng Mẫu 01 thêm 3 mục). */
    private List<String> missingDeclarationFields(PersonalEvaluation eval, PersonalEvaluationRequestDto request) {
        List<String> missing = new ArrayList<>();
        if (eval.getFormType() == null) missing.add("Biểu mẫu (Mẫu 01 / Mẫu 02)");
        com.fasterxml.jackson.databind.JsonNode c = null;
        try {
            if (request.getCriteriaScoresJson() != null) c = objectMapper.readTree(request.getCriteriaScoresJson());
        } catch (Exception ignored) {
            // JSON hỏng: coi như chưa điền
        }
        List<String[]> fields = new ArrayList<>(List.of(
                new String[]{"position", "Chức vụ, chức danh"}, new String[]{"politicalIdeology", "Tư tưởng chính trị"},
                new String[]{"ethicsLifestyle", "Phẩm chất đạo đức, lối sống"}, new String[]{"workStyle", "Tác phong, lề lối làm việc"},
                new String[]{"disciplineSense", "Ý thức tổ chức kỷ luật"}, new String[]{"taskPerformance", "Kết quả thực hiện nhiệm vụ"},
                new String[]{"serviceAttitude", "Thái độ phục vụ"}));
        if (Boolean.TRUE.equals(eval.getIsManager()) && eval.getFormType() == EvaluationFormType.MAU_01_VIEN_CHUC) {
            fields.add(new String[]{"unitOperationResult", "Kết quả hoạt động của đơn vị"});
            fields.add(new String[]{"leadershipCapacity", "Năng lực lãnh đạo, quản lý"});
            fields.add(new String[]{"solidarityCapacity", "Năng lực tập hợp, đoàn kết"});
        }
        // form sinh theo mẫu (phương án A): chỉ bắt buộc ô có trong mẫu của đợt; chưa có mẫu V3 → bộ ô cố định như trước
        java.util.Set<String> present = inputFieldService == null || eval.getPeriod() == null ? null
                : inputFieldService.presentBinds(eval.getFormType() == EvaluationFormType.MAU_02_NGUOI_LAO_DONG ? "MAU_02" : "MAU_01", eval.getPeriod().getId());
        java.util.function.Predicate<String> asks = k -> present == null || present.contains(k);
        for (String[] f : fields) if (asks.test(f[0]) && (c == null || c.path(f[0]).asText("").isBlank())) missing.add(f[1]);
        if (asks.test("strengths") && isBlank(request.getStrengths())) missing.add("Ưu điểm");
        if (asks.test("weaknesses") && isBlank(request.getWeaknesses())) missing.add("Khuyết điểm");
        if (asks.test("remedies") && isBlank(request.getRemedies())) missing.add("Hướng khắc phục");
        return missing;
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    private static String trimOrEmpty(String s) { return s == null ? "" : s.trim(); }

    private List<String> missingCstdcsReportFields(String json, String periodId) {
        com.fasterxml.jackson.databind.JsonNode node = null;
        try {
            if (json != null && !json.isBlank()) node = objectMapper.readTree(json);
        } catch (Exception ignored) {
            // JSON hỏng: coi như chưa điền
        }
        // form sinh theo mẫu Mẫu 6 của đợt: chỉ bắt buộc ô có trong mẫu (Tôn giáo đi cùng ô Dân tộc, tôn giáo); chưa có mẫu V3 → bộ ô cố định
        java.util.Set<String> present = inputFieldService == null || periodId == null ? null : inputFieldService.presentBinds("MAU_06_CSTDCS", periodId);
        if (present != null) {
            present = new java.util.HashSet<>(present);
            present.retainAll(fit.iuh.evaluation.template.EesInputFieldService.USER_BINDS.get("MAU_06_CSTDCS"));
            if (present.isEmpty()) present = null; // mẫu không có ô nhập lý lịch / thành tích → bộ ô cố định (FE cũng vậy)
        }
        List<String> missing = new ArrayList<>();
        for (String[] f : CSTDCS_REQUIRED_FIELDS) {
            if (present != null && !present.contains("religion".equals(f[0]) ? "ethnicity" : f[0])) continue;
            String v = node == null ? "" : node.path(f[0]).asText("");
            if (v.isBlank()) missing.add(f[1]);
        }
        // biến mới của mẫu Mẫu 6 lưu trong extraValues của báo cáo; ô bắt buộc phải hợp lệ
        if (missing.isEmpty() && inputFieldService != null && periodId != null) {
            java.util.Map<String, Object> extras = null;
            try {
                if (node != null && node.has("extraValues")) extras = objectMapper.convertValue(node.get("extraValues"), java.util.Map.class);
            } catch (Exception ignored) {
                // hỏng: coi như chưa điền
            }
            inputFieldService.requireValid("MAU_06_CSTDCS", periodId, extras);
        }
        return missing;
    }

    private static EligibilityResult resultForTitle(PersonalEligibilitySummaryDto eligibility, String title) {
        if (eligibility == null || title == null) return null;
        if (isCstdcsTitle(title)) return eligibility.getCstdcsResult();
        if (title.contains("LDTT")) return eligibility.getLdttResult();
        return null;
    }

    private PersonalEvaluationResponseDto toResponseDto(PersonalEvaluation eval, User targetUser) {
        PersonalEvaluationResponseDto dto = withWorkflowFlags(buildFull(eval, targetUser), eval);
        if (actionLogRepository != null && eval.getId() != null) {
            dto.setHistory(actionLogRepository.findByEvaluationIdOrderByCreatedAtAsc(eval.getId()).stream()
                    .map(l -> new fit.iuh.evaluation.dto.EvaluationActionLogDto(l.getAction().name(), l.getActorPersonalId(),
                            l.getActorName(), l.getNote(), l.getCreatedAt()))
                    .toList());
        }
        return dto;
    }

    private PersonalEvaluationResponseDto buildFull(PersonalEvaluation eval, User targetUser) {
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
                    .politicalIdeology(r.getPoliticalIdeology())
                    .ethicsLifestyle(r.getEthicsLifestyle())
                    .disciplineAwareness(r.getDisciplineAwareness())
                    .workStyle(r.getWorkStyle())
                    .dutyAssessment(r.getDutyAssessment())
                    .leadershipAssessment(r.getLeadershipAssessment())
                    .weaknesses(r.getWeaknesses())
                    .extraValues(extraValues(r.getExtraValuesJson()))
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
        EligibilityResult ldttResult = null;
        EligibilityResult cstdcsResult = null;
        List<MonthlyRatingItemDto> monthlyRatings = null;
        List<fit.iuh.innovation.service.innovation.InnovationQueryService.ApprovedInnovation> approvedInnovations = null;

        if (period != null && targetUser != null && eligibilityService != null) {
            try {
                PersonalEligibilitySummaryDto eligibility = eligibilityService.evaluatePersonalEligibility(targetUser.getId(), period.getId(), null);
                PersonalEvaluationSnapshot snapshot = eligibility != null ? eligibility.getSnapshot() : null;

                if (snapshot != null) {
                    ldttResult = eligibility.getLdttResult();
                    cstdcsResult = eligibility.getCstdcsResult();
                    monthlyRatings = eligibility.getMonthlyRatings();
                    approvedInnovations = eligibility.getApprovedInnovations();
                    workingMonths = snapshot.workingMonths();
                    isUnderSixMonths = snapshot.newHire() && workingMonths < 6;

                    if (snapshot.maxDisciplineSeverity() != null && snapshot.maxDisciplineSeverity().isWorseThanOrEqualTo(DisciplineSeverity.REPRIMAND)) {
                        hasActiveDiscipline = true;
                        if (disciplineRecordRepository != null) {
                            List<DisciplineRecord> dRecords = disciplineRecordRepository.findByPeriodIdAndUserIdIn(period.getId(), List.of(targetUser.getId()));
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

                    // Rào chắn chung không phụ thuộc mức tự xếp loại (kỷ luật, tháng C/D, mới tuyển, thiếu tháng A):
                    // thẩm định với mức tốt nhất (Xuất sắc) — nếu vẫn INELIGIBLE thì không thể đăng ký danh hiệu nào.
                    EligibilityResult bestCase = eligibility.getEmulationGateResult();
                    // Chờ dữ liệu (còn tháng T8 → T6 chưa có điểm; T7 đã tạm tính A) cũng chưa được đăng ký danh hiệu.
                    isEligibleForEmulation = bestCase == null || bestCase.eligible();
                    if (!isEligibleForEmulation) {
                        String reasons = String.join("; ", !bestCase.failedReasons().isEmpty()
                                ? bestCase.failedReasons()
                                : bestCase.pendingReasons().stream().map(r -> r + " — liên hệ Thư ký khoa").toList());
                        emulationIneligibleReason = hasActiveDiscipline && activeDisciplineReason != null
                                ? activeDisciplineReason + "; " + reasons : reasons;
                    }
                }
            } catch (org.springframework.dao.DataAccessException ex) {
                // Lỗi CSDL (thường do lần ghi trước đó bị từ chối) — không nuốt, để báo đúng nguyên nhân thay vì "transaction aborted".
                throw ex;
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
                .leaderComment(eval.getLeaderComment())
                .schoolRating(eval.getSchoolRating()).schoolComment(eval.getSchoolComment()).schoolRatingNote(eval.getSchoolRatingNote())
                .signatureUrl(eval.getSignatureUrl())
                .leaderSignatureUrl(eval.getLeaderSignatureUrl())
                .leaderSignerName(eval.getLeaderSignerName())
                .signedAt(eval.getSignedAt())
                .cstdcsReportJson(eval.getCstdcsReportJson())
                .extraValues(extraValues(eval.getExtraValuesJson()))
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
                .monthlyRatings(monthlyRatings)
                .approvedInnovations(approvedInnovations)
                .ldttResult(ldttResult)
                .cstdcsResult(cstdcsResult)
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
