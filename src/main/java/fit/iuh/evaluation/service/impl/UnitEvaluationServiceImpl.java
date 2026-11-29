package fit.iuh.evaluation.service.impl;

import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.UnitEvaluationRequestDto;
import fit.iuh.evaluation.dto.UnitEvaluationResponseDto;
import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.dto.UnitPrecheckSummaryDto;
import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.UnitEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.UnitEvaluation;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.DossierWindowPolicy;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
import fit.iuh.evaluation.service.EvaluationEligibilityService;
import fit.iuh.evaluation.service.UnitEvaluationService;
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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UnitEvaluationServiceImpl implements UnitEvaluationService {

    fit.iuh.evaluation.template.EesMainFormValues formValues;

    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

    UnitEvaluationRepository unitEvaluationRepository;
    /** Mẫu 07 sinh theo mẫu của đợt: ô bắt buộc theo mẫu. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.template.EesInputFieldService inputFieldService;

    /** Ô Mẫu 07 bắt buộc theo mẫu của đợt (chưa có service: tất cả như trước). */
    java.util.Set<String> mau07Asked(String periodId) {
        return inputFieldService == null ? null : inputFieldService.requiredBinds("MAU_07_DON_VI", periodId);
    }
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.service.MeetingOutcome outcome;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.voting.repository.VoteSessionRepository voteSessionRepository;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.voting.repository.VoteCandidateRepository voteCandidateRepository;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.evaluation.voting.service.VotingService votingService;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.evaluation.repository.EmulationDossierRepository emulationDossierRepository;
    EvaluationPeriodRepository periodRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    DisciplineRecordRepository disciplineRecordRepository;
    EvaluationEligibilityService eligibilityService;

    @Override
    @Transactional
    public UnitEvaluationResponseDto getUnitEvaluation(String periodId, String departmentId, String actorPersonalId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        UnitEvaluation eval = unitEvaluationRepository
                .findByPeriodIdAndDepartmentId(periodId, departmentId)
                .orElseGet(() -> {
                    UnitEvaluation newEval = UnitEvaluation.builder()
                            .period(period)
                            .departmentId(dept.getId())
                            .status(UnitEvaluationStatus.DRAFT)
                            .createdBy(actorPersonalId)
                            .build();
                    return unitEvaluationRepository.save(newEval);
                });

        // Tự động kiểm tra kỷ luật để tính trần xếp loại ("Worst-case wins")
        applyDisciplineRatingCap(eval, period, dept);

        return toResponseDto(eval, dept, period);
    }

    /** Hồ sơ đơn vị đã nộp: khoá phần tập thể (Mẫu 07, mức xếp loại); mở lại khi bị trả về. */
    private void requireDossierEditable(EvaluationPeriod period, Department dept) {
        if (emulationDossierRepository == null) return;
        var d = emulationDossierRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId()).orElse(null);
        if (d != null && d.getStatus() != null && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.DRAFT
                && d.getStatus() != fit.iuh.evaluation.entity.enums.EmulationDossierStatus.RETURNED)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không sửa phần tập thể (chỉ sửa khi bị trả về).");
    }

    /** Mức xếp loại đơn vị vượt trần do kỷ luật (khiển trách: tối đa HTT; cảnh cáo trở lên: tối đa HTNV) → lý do; null nếu hợp lệ. */
    @Override
    @Transactional(readOnly = true)
    public String ratingCapViolation(String periodId, String departmentId, AnnualEvaluationRating proposed) {
        var pre = getUnitPrecheckSummary(periodId, departmentId);
        return Boolean.TRUE.equals(pre.getIsRatingCapped()) && isRatingHigherThanCap(proposed, pre.getRatingCap()) ? pre.getCapReason() : null;
    }

    /** Bình xét tập thể chỉ sau khi vào giai đoạn bình xét và bình xét cá nhân (vòng 1, xếp loại lại, vòng 2) đã xong. */
    private void requirePersonalVotingDone(EvaluationPeriod period, Department dept) {
        String notStarted = fit.iuh.evaluation.policy.DossierWindowPolicy.meetingNotStartedReason(period, new Date());
        if (notStarted != null) throw new AppException(ErrorCode.INVALID_REQUEST, notStarted);
        if (votingService != null && !votingService.meetingFinished(period.getId(), dept.getId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Cần xong bình xét thi đua cá nhân trước khi bình xét tập thể.");
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto saveDraft(UnitEvaluationRequestDto request, String actorPersonalId) {
        access.requireDepartment(request.getDepartmentId());
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());
        requirePersonalVotingDone(period, dept);
        requireDossierEditable(period, dept);

        UnitEvaluation eval = unitEvaluationRepository
                .findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .orElseGet(() -> UnitEvaluation.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .status(UnitEvaluationStatus.DRAFT)
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(eval, request);
        eval.setStatus(UnitEvaluationStatus.DRAFT);
        eval.setUpdatedBy(actorPersonalId);

        applyDisciplineRatingCap(eval, period, dept);

        UnitEvaluation saved = unitEvaluationRepository.saveAndFlush(eval);
        formValues.saveUnitCriteria(saved, actorPersonalId);
        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto submitUnitEvaluation(UnitEvaluationRequestDto request, String actorPersonalId) {
        access.requireDepartment(request.getDepartmentId());
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        // Kiểm tra hạn chót nộp cấp Đơn vị (20/7 16h00)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hiện không ở trạng thái mở");
        }
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline())) {
            throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, "Đã quá hạn chót nộp hồ sơ đánh giá cấp đơn vị (20/7 16h00)");
        }
        requirePersonalVotingDone(period, dept);

        // Lấy bản ghi với khóa bi quan chống tranh chấp
        UnitEvaluation eval = unitEvaluationRepository
                .findByPeriodIdAndDepartmentIdWithLock(period.getId(), dept.getId())
                .orElseGet(() -> UnitEvaluation.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(eval, request);
        if (eval.getProposedRating() == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mức xếp loại đơn vị đề xuất.");
        }
        var precheck = getUnitPrecheckSummary(period.getId(), dept.getId());
        eval.setCriteriaScoresJson(validatedCriteria(eval.getCriteriaScoresJson(),
                new CriteriaII1(precheck.getCriteriaII1Level(), precheck.getCriteriaII1Score(), precheck.getCriteriaII1Reason()),
                mau07Asked(period.getId())));
        applyDisciplineRatingCap(eval, period, dept);

        // Kiểm tra vi phạm trần xếp loại do kỷ luật
        if (Boolean.TRUE.equals(eval.getIsRatingCapped()) && eval.getRatingCap() != null) {
            if (isRatingHigherThanCap(eval.getProposedRating(), eval.getRatingCap())) {
                throw new AppException(ErrorCode.RATING_CAP_VIOLATED, eval.getCapReason());
            }
        }

        eval.setStatus(UnitEvaluationStatus.SUBMITTED);
        eval.setSubmittedAt(new Date());
        eval.setSubmittedBy(actorPersonalId);
        eval.setUpdatedBy(actorPersonalId);

        UnitEvaluation saved = unitEvaluationRepository.saveAndFlush(eval);
        formValues.saveUnitCriteria(saved, actorPersonalId);


        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto appraiseUnitEvaluation(
            String id,
            Double appraisalScore,
            AnnualEvaluationRating appraisalRating,
            String appraisalComment,
            String actorPersonalId
    ) {
        UnitEvaluation eval = unitEvaluationRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.UNIT_EVALUATION_NOT_FOUND));

        eval.setAppraisalScore(appraisalScore);
        eval.setAppraisalRating(appraisalRating);
        eval.setAppraisalComment(appraisalComment);
        eval.setStatus(UnitEvaluationStatus.APPRAISED);
        eval.setUpdatedBy(actorPersonalId);

        UnitEvaluation saved = unitEvaluationRepository.save(eval);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto returnUnitEvaluation(String id, String reason, String actorPersonalId) {
        UnitEvaluation eval = unitEvaluationRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.UNIT_EVALUATION_NOT_FOUND));

        eval.setStatus(UnitEvaluationStatus.RETURNED);
        eval.setAppraisalComment("TRẢ VỀ: " + reason);
        eval.setUpdatedBy(actorPersonalId);

        UnitEvaluation saved = unitEvaluationRepository.save(eval);
        Department dept = getDepartmentById(saved.getDepartmentId());
        return toResponseDto(saved, dept, saved.getPeriod());
    }

    @Override
    @Transactional(readOnly = true)
    public UnitPrecheckSummaryDto getUnitPrecheckSummary(String periodId, String departmentId) {
        access.requireDepartment(departmentId);
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        // Chỉ cán bộ thuộc diện đánh giá (đang hoạt động, không phải tài khoản hệ thống)
        List<User> staff = userRepository.findByDepartment_Id(dept.getId()).stream().filter(User::isEvaluatedStaff).toList();
        int totalStaff = staff.size();
        List<String> userIds = staff.stream().map(User::getId).toList();

        List<PersonalEvaluation> evaluations = userIds.isEmpty() ? List.of() :
                personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);

        int submittedCount = (int) evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .count();
        // Danh sách bình xét chỉ gồm hồ sơ đã duyệt; hồ sơ chờ duyệt / bị trả về bị loại khi chốt danh sách
        int approvedCount = (int) evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .count();
        int pendingApprovalCount = (int) evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isAwaitingApproval())
                .count();
        int returnedCount = (int) evaluations.stream()
                .filter(e -> e.getStatus() == PersonalEvaluationStatus.RETURNED)
                .count();

        // Số cá nhân đạt LĐTT / CSTĐCS theo kết quả họp (PHASE-10 WP2–WP4): LĐTT xét lại theo mức đơn vị chốt + điểm tháng
        // thật (MeetingOutcome); CSTĐCS = số người được bầu ở vòng 2 (chưa bầu thì số người còn đủ điều kiện).
        List<PersonalEvaluation> approved = evaluations.stream().filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation()).toList();
        if (outcome != null) outcome.warm(approved);
        long ldttCount = outcome == null ? 0 : approved.stream().filter(e -> outcome.ldtt(e).eligible()).count();
        long cstdcsCount = electedCstdcs(period, dept)
                .orElseGet(() -> outcome == null ? 0L : approved.stream().filter(e -> outcome.cstdcs(e).eligible()).count());

        // CV 882 tr.5: trần CSTĐCS = 15% số cá nhân đạt LĐTT của đơn vị
        int cstdcsQuota = EligibilityEngine.calculateUnitCstdcsCeiling((int) ldttCount, null);

        // Kỷ luật
        DisciplineSeverity maxSeverity = findMaxDisciplineSeverity(userIds, period);
        CriteriaII1 ii1 = criteriaII1(approved, maxSeverity);
        boolean isCapped = false;
        AnnualEvaluationRating ratingCap = null;
        String capReason = null;

        if (maxSeverity.isWorseThanOrEqualTo(DisciplineSeverity.WARNING)) {
            isCapped = true;
            ratingCap = AnnualEvaluationRating.HOAN_THANH_NHIEM_VU;
            capReason = "Đơn vị có cá nhân bị kỷ luật từ Cảnh cáo trở lên (" + maxSeverity.name() + "). Mức xếp loại tối đa là Hoàn thành nhiệm vụ.";
        } else if (maxSeverity == DisciplineSeverity.REPRIMAND) {
            isCapped = true;
            ratingCap = AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;
            capReason = "Đơn vị có cá nhân bị kỷ luật Khiển trách. Mức xếp loại tối đa là Hoàn thành tốt nhiệm vụ (không được đạt Xuất sắc).";
        }

        // Đánh giá danh hiệu Tập thể
        long completedStaffCount = evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation())
                .filter(e -> fit.iuh.evaluation.service.MeetingOutcome.rating(e) != AnnualEvaluationRating.KHONG_HOAN_THANH_NHIEM_VU)
                .count();
        // Mức độ hoàn thành nhiệm vụ của đơn vị: kết quả thẩm định nếu đã có, nếu chưa thì mức đơn vị tự đề xuất
        AnnualEvaluationRating unitRating = unitEvaluationRepository.findByPeriodIdAndDepartmentId(period.getId(), dept.getId())
                .map(u -> u.getAppraisalRating() != null ? u.getAppraisalRating() : u.getProposedRating())
                .orElse(null);

        UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                .unitId(dept.getId())
                .unitName(dept.getDepartmentName())
                .unitRating(unitRating)
                .totalStaffCount(totalStaff)
                .completedTaskStaffCount((int) completedStaffCount)
                .ldttStaffCount((int) ldttCount)
                .cstdcsStaffCount((int) cstdcsCount)
                .maxStaffDisciplineSeverity(maxSeverity)
                .build();

        EligibilityResult ldttResult = EligibilityEngine.evaluateUnitLdtt(snapshot, null);
        EligibilityResult ldxsResult = EligibilityEngine.evaluateUnitLdxs(snapshot, null);

        List<String> collectiveFailedReasons = new ArrayList<>();
        collectiveFailedReasons.addAll(ldttResult.failedReasons());
        collectiveFailedReasons.addAll(ldxsResult.failedReasons());

        return UnitPrecheckSummaryDto.builder()
                .departmentId(dept.getId())
                .departmentName(dept.getDepartmentName())
                .periodId(period.getId())
                .totalStaff(totalStaff)
                .submittedStaffCount(submittedCount)
                .approvedStaffCount(approvedCount)
                .pendingApprovalCount(pendingApprovalCount)
                .returnedCount(returnedCount)
                .reviewDeadline(DossierWindowPolicy.reviewDeadline(period))
                .listFrozen(DossierWindowPolicy.isListFrozen(period, new java.util.Date()))
                .eligibleLdttCount((int) ldttCount)
                .cstdcsQuota(cstdcsQuota)
                .maxDisciplineSeverity(maxSeverity.name())
                .isRatingCapped(isCapped)
                .ratingCap(ratingCap)
                .capReason(capReason)
                .unitEligibleLdtt(ldttResult.eligible())
                .unitEligibleLdxs(ldxsResult.eligible())
                .collectiveFailedReasons(collectiveFailedReasons)
                .unitRating(unitRating)
                .eligibleCstdcsCount((int) cstdcsCount)
                .unitLdttResult(ldttResult)
                .unitLdxsResult(ldxsResult)
                .criteriaII1Level(ii1.level())
                .criteriaII1Score(ii1.score())
                .criteriaII1Reason(ii1.reason())
                .build();
    }

    /** Mẫu 07 — Tiêu chí II.1, tính từ mức đơn vị chốt của các hồ sơ đã bình xét và kỷ luật trong đơn vị (PHASE-13 E2). */
    record CriteriaII1(String level, Integer score, String reason) {}

    static CriteriaII1 criteriaII1(List<PersonalEvaluation> reviewed, DisciplineSeverity maxSeverity) {
        if (maxSeverity.isWorseThanOrEqualTo(DisciplineSeverity.WARNING))
            return new CriteriaII1("1.4", 0, "Có viên chức, người lao động bị kỷ luật từ Cảnh cáo trở lên.");
        List<AnnualEvaluationRating> ratings = reviewed.stream().map(fit.iuh.evaluation.service.MeetingOutcome::rating)
                .filter(java.util.Objects::nonNull).toList();
        if (maxSeverity == DisciplineSeverity.REPRIMAND || ratings.contains(AnnualEvaluationRating.KHONG_HOAN_THANH_NHIEM_VU))
            return new CriteriaII1("1.3", 30, "Có kỷ luật Khiển trách hoặc có người không hoàn thành nhiệm vụ.");
        if (ratings.isEmpty()) return new CriteriaII1(null, null, "Chưa có hồ sơ được bình xét.");
        long good = ratings.stream().filter(r -> r == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU
                || r == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU).count();
        boolean excellent = ratings.contains(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);
        double pct = good * 100.0 / ratings.size();
        String basis = String.format("%d/%d người (%.1f%%) hoàn thành tốt trở lên%s.", good, ratings.size(), pct,
                excellent ? ", có người hoàn thành xuất sắc" : ", không có người hoàn thành xuất sắc");
        if (pct >= 70 && excellent) return new CriteriaII1("1.1", 60, basis);
        if (pct >= 60) return new CriteriaII1("1.2", 50, basis);
        // shortcut: Mẫu 07 không có mức cho "100% hoàn thành nhưng < 60% hoàn thành tốt" — để trống, chờ quy định của Trường
        return new CriteriaII1(null, null, basis + " Không thuộc mức nào của Mẫu 07 (cần dưới 60%).");
    }

    /** Bảng điểm Mẫu 07 khi nộp: Tiêu chí I đủ 5 mục 0–20, II.2 chọn 1 mức, II.3 số nhiệm vụ 0–5; II.1 do hệ thống ghi đè. */
    static String validatedCriteria(String json, CriteriaII1 ii1) {
        return validatedCriteria(json, ii1, null);
    }

    /**
     * Mẫu 07 sinh theo mẫu của đợt: chỉ bắt buộc ô Trưởng khoa phải nhập có trong mẫu (asked = khoá i1..i5, ii2, ii3; null = tất cả).
     * Ô có giá trị thì luôn phải hợp lệ.
     */
    static String validatedCriteria(String json, CriteriaII1 ii1, java.util.Set<String> asked) {
        java.util.Map<String, Object> c;
        try {
            c = json == null || json.isBlank() ? new java.util.LinkedHashMap<>()
                    : new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, java.util.LinkedHashMap.class);
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bảng điểm Mẫu 07 không hợp lệ.");
        }
        List<String> missing = new ArrayList<>();
        java.util.function.Predicate<String> ask = k -> asked == null || asked.contains(k);
        for (int i = 1; i <= 5; i++) {
            Object v = c.get("i" + i);
            if (v == null && !ask.test("i" + i)) continue;
            if (!(v instanceof Number n) || n.intValue() < 0 || n.intValue() > 20 || n.doubleValue() != n.intValue())
                missing.add("Tiêu chí I mục " + i + " (0–20)");
        }
        Object ii2 = c.get("ii2Level");
        if ((ii2 != null || ask.test("ii2")) && !java.util.Set.of("2.1", "2.2", "2.3", "2.4", "2.5").contains(String.valueOf(ii2)))
            missing.add("Tiêu chí II.2 (chọn 1 mức)");
        Object ii3 = c.get("ii3Count");
        if ((ii3 != null || ask.test("ii3")) && (!(ii3 instanceof Number n3) || n3.intValue() < 0 || n3.intValue() > 5))
            missing.add("Tiêu chí II.3 (0–5 nhiệm vụ)");
        if (!missing.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Phiếu Mẫu 07 còn thiếu: " + String.join(", ", missing) + ".");
        c.put("ii1Level", ii1.level());
        c.put("ii1Score", ii1.score());
        return JsonUtils.toJson(c);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnitEvaluationResponseDto> getUnitEvaluationsByPeriod(String periodId) {
        EvaluationPeriod period = getPeriodById(periodId);
        List<UnitEvaluation> list = unitEvaluationRepository.findByPeriodId(period.getId());
        return list.stream().map(e -> {
            Department dept = departmentRepository.findById(e.getDepartmentId()).orElse(null);
            return toResponseDto(e, dept, period);
        }).toList();
    }

    // ── Helper logic ─────────────────────────────────────────────────────────

    /** Số người được bầu CSTĐCS ở vòng 2 của cuộc họp đơn vị (đã kết thúc); trống nếu chưa bầu. */
    private java.util.Optional<Long> electedCstdcs(EvaluationPeriod period, Department dept) {
        if (voteSessionRepository == null) return java.util.Optional.empty();
        return voteSessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(period.getId(), dept.getId(),
                        fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS)
                .filter(v -> v.getStatus() != fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.OPENED)
                .map(v -> voteCandidateRepository.findBySessionIdOrderByOrderIndexAsc(v.getId()).stream()
                        .filter(c -> Boolean.TRUE.equals(c.getIsPassed())).count());
    }

    private void updateFields(UnitEvaluation eval, UnitEvaluationRequestDto req) {
        eval.setWorkReportSummary(req.getWorkReportSummary());
        eval.setCriteriaScoresJson(req.getCriteriaScoresJson());
        eval.setTotalSelfScore(req.getTotalSelfScore() != null ? req.getTotalSelfScore() : 0.0);
        eval.setProposedRating(req.getProposedRating()); // không điền sẵn — đơn vị tự chọn (PHASE-10 WP4)
        eval.setMeetingMinutesSummary(req.getMeetingMinutesSummary());
        eval.setMeetingDate(req.getMeetingDate());
        eval.setAttendeeCount(req.getAttendeeCount() != null ? req.getAttendeeCount() : 0);
        eval.setTotalStaffCount(req.getTotalStaffCount() != null ? req.getTotalStaffCount() : 0);
        eval.setVoteRatio(req.getVoteRatio() != null ? req.getVoteRatio() : 0.0);
    }

    private void applyDisciplineRatingCap(UnitEvaluation eval, EvaluationPeriod period, Department dept) {
        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        List<String> userIds = staff.stream().map(User::getId).toList();
        DisciplineSeverity maxSeverity = findMaxDisciplineSeverity(userIds, period);

        eval.setMaxDisciplineSeverity(maxSeverity.name());
        if (maxSeverity.isWorseThanOrEqualTo(DisciplineSeverity.WARNING)) {
            eval.setIsRatingCapped(true);
            eval.setRatingCap(AnnualEvaluationRating.HOAN_THANH_NHIEM_VU);
            eval.setCapReason("Đơn vị có cá nhân bị kỷ luật từ Cảnh cáo trở lên (" + maxSeverity.name() + "). Mức xếp loại tối đa là Hoàn thành nhiệm vụ.");
        } else if (maxSeverity == DisciplineSeverity.REPRIMAND) {
            eval.setIsRatingCapped(true);
            eval.setRatingCap(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU);
            eval.setCapReason("Đơn vị có cá nhân bị kỷ luật Khiển trách. Mức xếp loại tối đa là Hoàn thành tốt nhiệm vụ (không được đạt Xuất sắc).");
        } else {
            eval.setIsRatingCapped(false);
            eval.setRatingCap(null);
            eval.setCapReason(null);
        }
    }

    private DisciplineSeverity findMaxDisciplineSeverity(List<String> userIds, EvaluationPeriod period) {
        if (userIds.isEmpty()) return DisciplineSeverity.NONE;
        List<DisciplineRecord> records = disciplineRecordRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);
        DisciplineSeverity max = DisciplineSeverity.NONE;
        for (DisciplineRecord r : records) {
            DisciplineSeverity sev = r.getDisciplineLevel();
            if (sev != null && sev.getLevel() > max.getLevel()) {
                max = sev;
            }
        }
        return max;
    }

    private boolean isRatingHigherThanCap(AnnualEvaluationRating rating, AnnualEvaluationRating cap) {
        if (rating == null || cap == null) return false;
        int rRank = getRatingRank(rating);
        int capRank = getRatingRank(cap);
        return rRank > capRank;
    }

    private int getRatingRank(AnnualEvaluationRating rating) {
        return switch (rating) {
            case KHONG_HOAN_THANH_NHIEM_VU -> 0;
            case HOAN_THANH_NHIEM_VU -> 1;
            case HOAN_THANH_TOT_NHIEM_VU -> 2;
            case HOAN_THANH_XUAT_SAC_NHIEM_VU -> 3;
        };
    }

    private UnitEvaluationResponseDto toResponseDto(UnitEvaluation eval, Department dept, EvaluationPeriod period) {
        formValues.loadUnit(eval);
        return UnitEvaluationResponseDto.builder()
                .id(eval.getId())
                .periodId(period != null ? period.getId() : null)
                .academicYear(period != null ? period.getAcademicYear() : null)
                .periodName(period != null ? period.getName() : null)
                .departmentId(dept != null ? dept.getId() : eval.getDepartmentId())
                .departmentName(dept != null ? dept.getDepartmentName() : "")
                .status(eval.getStatus())
                .workReportSummary(eval.getWorkReportSummary())
                .criteriaScoresJson(eval.getCriteriaScoresJson())
                .totalSelfScore(eval.getTotalSelfScore())
                .proposedRating(eval.getProposedRating())
                .maxDisciplineSeverity(eval.getMaxDisciplineSeverity())
                .isRatingCapped(eval.getIsRatingCapped())
                .ratingCap(eval.getRatingCap())
                .capReason(eval.getCapReason())
                .meetingMinutesSummary(eval.getMeetingMinutesSummary())
                .meetingDate(eval.getMeetingDate())
                .attendeeCount(eval.getAttendeeCount())
                .totalStaffCount(eval.getTotalStaffCount())
                .voteRatio(eval.getVoteRatio())
                .appraisalScore(eval.getAppraisalScore())
                .appraisalRating(eval.getAppraisalRating())
                .schoolCriteriaJson(eval.getSchoolCriteriaJson())
                .appraisalComment(eval.getAppraisalComment())
                .version(eval.getVersion())
                .submittedAt(eval.getSubmittedAt())
                .submittedBy(eval.getSubmittedBy())
                .createdAt(eval.getCreatedAt())
                .updatedAt(eval.getUpdatedAt())
                .build();
    }

    private EvaluationPeriod getPeriodById(String id) {
        return periodRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    private Department getDepartmentById(String id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
    }
}

