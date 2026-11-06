package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogRepository;
import fit.iuh.shared.util.JsonUtils;
import fit.iuh.evaluation.dto.UnitEvaluationRequestDto;
import fit.iuh.evaluation.dto.UnitEvaluationResponseDto;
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
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UnitEvaluationServiceImpl implements UnitEvaluationService {

    UnitEvaluationRepository unitEvaluationRepository;
    EvaluationPeriodRepository periodRepository;
    DepartmentRepository departmentRepository;
    UserRepository userRepository;
    PersonalEvaluationRepository personalEvaluationRepository;
    DisciplineRecordRepository disciplineRecordRepository;
    AuditLogRepository auditLogRepository;

    @Override
    @Transactional
    public UnitEvaluationResponseDto getUnitEvaluation(String periodId, String departmentId, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        UnitEvaluation eval = unitEvaluationRepository
                .findByPeriodIdAndDepartmentId(periodId, departmentId)
                .orElseGet(() -> {
                    UnitEvaluation newEval = UnitEvaluation.builder()
                            .period(period)
                            .departmentId(dept.getId())
                            .status(UnitEvaluationStatus.DRAFT)
                            .proposedRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                            .createdBy(actorPersonalId)
                            .build();
                    return unitEvaluationRepository.save(newEval);
                });

        // Tự động kiểm tra kỷ luật để tính trần xếp loại ("Worst-case wins")
        applyDisciplineRatingCap(eval, period, dept);

        return toResponseDto(eval, dept, period);
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto saveDraft(UnitEvaluationRequestDto request, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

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

        UnitEvaluation saved = unitEvaluationRepository.save(eval);
        return toResponseDto(saved, dept, period);
    }

    @Override
    @Transactional
    public UnitEvaluationResponseDto submitUnitEvaluation(UnitEvaluationRequestDto request, String actorPersonalId) {
        EvaluationPeriod period = getPeriodById(request.getPeriodId());
        Department dept = getDepartmentById(request.getDepartmentId());

        // Kiểm tra hạn chót nộp cấp Đơn vị (20/7 16h00)
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đánh giá hiện không ở trạng thái mở");
        }
        if (period.getUnitDeadline() != null && new Date().after(period.getUnitDeadline())) {
            throw new AppException(ErrorCode.PERIOD_DEADLINE_EXCEEDED, "Đã quá hạn chót nộp hồ sơ đánh giá cấp đơn vị (20/7 16h00)");
        }

        // Lấy bản ghi với khóa bi quan chống tranh chấp
        UnitEvaluation eval = unitEvaluationRepository
                .findByPeriodIdAndDepartmentIdWithLock(period.getId(), dept.getId())
                .orElseGet(() -> UnitEvaluation.builder()
                        .period(period)
                        .departmentId(dept.getId())
                        .createdBy(actorPersonalId)
                        .build());

        updateFields(eval, request);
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

        UnitEvaluation saved = unitEvaluationRepository.save(eval);

        // Ghi AuditLog
        try {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(actorPersonalId)
                    .actorRole("UNIT_MANAGER")
                    .actionType("SUBMIT_UNIT_EVALUATION")
                    .targetEntityType("ees_unit_evaluations")
                    .targetEntityId(saved.getId())
                    .detailsJson(JsonUtils.mapToJson("departmentName", dept != null ? dept.getDepartmentName() : null))
                    .build());
        } catch (Exception ignored) {}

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
        EvaluationPeriod period = getPeriodById(periodId);
        Department dept = getDepartmentById(departmentId);

        List<User> staff = userRepository.findByDepartment_Id(dept.getId());
        int totalStaff = staff.size();
        List<String> userIds = staff.stream().map(User::getId).toList();

        List<PersonalEvaluation> evaluations = userIds.isEmpty() ? List.of() :
                personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), userIds);

        int submittedCount = (int) evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .count();

        // Đếm số người đạt LĐTT (có tự xếp loại HTTNV hoặc HTXSNV, registeredTitles chứa TITLE_LDTT_CN và hồ sơ đã nộp/duyệt, không phải nháp hoặc bị trả về)
        long ldttCount = evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .filter(e -> e.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU ||
                             e.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .filter(e -> e.getRegisteredTitlesJson() != null && e.getRegisteredTitlesJson().contains("TITLE_LDTT_CN"))
                .count();

        int cstdcsQuota = EligibilityEngine.calculateUnitCstdcsCeiling((int) ldttCount, null);

        // Kỷ luật
        DisciplineSeverity maxSeverity = findMaxDisciplineSeverity(userIds, period);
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
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .filter(e -> e.getSelfRating() != AnnualEvaluationRating.KHONG_HOAN_THANH_NHIEM_VU)
                .count();
        long cstdcsCount = evaluations.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                .filter(e -> e.getSelfRating() == AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .filter(e -> e.getRegisteredTitlesJson() != null &&
                        (e.getRegisteredTitlesJson().contains("TITLE_CSTĐCS") || e.getRegisteredTitlesJson().contains("TITLE_CSTDCS")))
                .count();

        UnitEvaluationSnapshot snapshot = new UnitEvaluationSnapshot(
                dept.getId(),
                dept.getDepartmentName(),
                totalStaff,
                (int) completedStaffCount,
                (int) ldttCount,
                (int) cstdcsCount,
                maxSeverity
        );

        EligibilityResult ldttResult = EligibilityEngine.evaluateUnitLdtt(snapshot, null);
        EligibilityResult ldxsResult = EligibilityEngine.evaluateUnitLdxs(snapshot, null);

        List<String> collectiveFailedReasons = new ArrayList<>();
        if (!ldttResult.eligible()) collectiveFailedReasons.addAll(ldttResult.failedReasons());
        if (!ldxsResult.eligible()) collectiveFailedReasons.addAll(ldxsResult.failedReasons());

        return UnitPrecheckSummaryDto.builder()
                .departmentId(dept.getId())
                .departmentName(dept.getDepartmentName())
                .periodId(period.getId())
                .totalStaff(totalStaff)
                .submittedStaffCount(submittedCount)
                .eligibleLdttCount((int) ldttCount)
                .cstdcsQuota(cstdcsQuota)
                .maxDisciplineSeverity(maxSeverity.name())
                .isRatingCapped(isCapped)
                .ratingCap(ratingCap)
                .capReason(capReason)
                .unitEligibleLdtt(ldttResult.eligible())
                .unitEligibleLdxs(ldxsResult.eligible())
                .collectiveFailedReasons(collectiveFailedReasons)
                .build();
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

    private void updateFields(UnitEvaluation eval, UnitEvaluationRequestDto req) {
        eval.setWorkReportSummary(req.getWorkReportSummary());
        eval.setCriteriaScoresJson(req.getCriteriaScoresJson());
        eval.setTotalSelfScore(req.getTotalSelfScore() != null ? req.getTotalSelfScore() : 0.0);
        eval.setProposedRating(req.getProposedRating() != null ? req.getProposedRating() : AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU);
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
        LocalDate start = period.getStartDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate end = period.getEndDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();

        List<DisciplineRecord> records = disciplineRecordRepository.findActiveDisciplinesForUsersInPeriod(userIds, start, end);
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

