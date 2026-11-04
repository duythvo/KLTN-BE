package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.EvaluationEligibilityService;
import fit.iuh.evaluation.service.EvaluationPeriodService;
import fit.iuh.evaluation.service.RuleSetService;
import fit.iuh.innovation.service.innovation.InnovationQueryService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EvaluationEligibilityServiceImpl implements EvaluationEligibilityService {

    UserRepository userRepository;
    EvaluationPeriodService periodService;
    RuleSetService ruleSetService;
    MonthlyRatingRepository monthlyRatingRepository;
    DisciplineRecordRepository disciplineRecordRepository;
    InnovationQueryService innovationQueryService;

    @Override
    @Transactional(readOnly = true)
    public PersonalEvaluationSnapshot buildPersonalSnapshot(String userId, String periodId) {
        User user = userRepository.findById(userId)
                .or(() -> userRepository.findByPersonalId(userId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED, "Mã nhân sự [" + userId + "] không tồn tại trong hệ thống IUH"));

        EvaluationPeriod period = periodService.getPeriodById(periodId);

        // 1. Lấy danh sách xếp loại tháng
        List<MonthlyRating> ratings = monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc(userId, periodId);
        List<MonthlyRatingGrade> monthlyGrades = ratings.stream()
                .map(MonthlyRating::getRating)
                .toList();

        // 2. Tính kỷ luật cao nhất (Worst-case Wins)
        LocalDate startDate = period.getStartDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate endDate = period.getEndDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        List<DisciplineRecord> disciplines = disciplineRecordRepository.findActiveDisciplinesInPeriod(userId, startDate, endDate);

        DisciplineSeverity maxSeverity = disciplines.stream()
                .map(DisciplineRecord::getDisciplineLevel)
                .max(Comparator.comparingInt(DisciplineSeverity::getLevel))
                .orElse(DisciplineSeverity.NONE);

        // 3. Tra cứu Sáng kiến qua bridge interface (Decoupled)
        boolean hasApprovedInnovation = innovationQueryService.hasApprovedInnovation(userId, period.getAcademicYear());

        // 4. Xác định vai trò Giảng viên hay Chuyên viên
        boolean isFaculty = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> "GIANG_VIEN".equalsIgnoreCase(r.getName()));

        return PersonalEvaluationSnapshot.builder()
                .staffId(user.getPersonalId())
                .fullName(user.getFullName())
                .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU) // Mặc định từ đánh giá viên chức
                .monthlyRatings(monthlyGrades)
                .maxDisciplineSeverity(maxSeverity)
                .isFacultyMember(isFaculty)
                .teachingQuotaMet(true) // Sẽ liên kết hệ thống Quản lý Đào tạo / tự kê khai
                .nckhQuotaMet(true)     // Sẽ liên kết hệ thống QLKH / tự kê khai
                .hasApprovedInnovation(hasApprovedInnovation)
                .workingMonths(12)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public EligibilityResult evaluatePersonalLdtt(String userId, String periodId) {
        PersonalEvaluationSnapshot snapshot = buildPersonalSnapshot(userId, periodId);
        RuleSetConfigSnapshot rules = ruleSetService.getActiveRuleSetSnapshot(periodId);
        return EligibilityEngine.evaluatePersonalLdtt(snapshot, rules);
    }

    @Override
    @Transactional(readOnly = true)
    public EligibilityResult evaluatePersonalCstdcs(String userId, String periodId) {
        PersonalEvaluationSnapshot snapshot = buildPersonalSnapshot(userId, periodId);
        RuleSetConfigSnapshot rules = ruleSetService.getActiveRuleSetSnapshot(periodId);
        return EligibilityEngine.evaluatePersonalCstdcs(snapshot, rules);
    }

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId) {
        PersonalEvaluationSnapshot snapshot = buildPersonalSnapshot(userId, periodId);
        RuleSetConfigSnapshot rules = ruleSetService.getActiveRuleSetSnapshot(periodId);

        EligibilityResult ldtt = EligibilityEngine.evaluatePersonalLdtt(snapshot, rules);
        EligibilityResult cstdcs = EligibilityEngine.evaluatePersonalCstdcs(snapshot, rules);

        fit.iuh.evaluation.engine.enums.AwardTitle highest = null;
        if (cstdcs.eligible()) {
            highest = fit.iuh.evaluation.engine.enums.AwardTitle.TITLE_CSTDCS;
        } else if (ldtt.eligible()) {
            highest = fit.iuh.evaluation.engine.enums.AwardTitle.TITLE_LDTT_CN;
        }

        fit.iuh.shared.entity.User user = userRepository.findById(userId).orElse(null);

        return fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto.builder()
                .userId(userId)
                .personalId(user != null ? user.getPersonalId() : "")
                .fullName(user != null ? user.getFullName() : "")
                .periodId(periodId)
                .snapshot(snapshot)
                .ldttResult(ldtt)
                .cstdcsResult(cstdcs)
                .highestEligibleTitle(highest)
                .build();
    }
}
