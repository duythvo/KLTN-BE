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
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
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
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;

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
    PersonalEvaluationRepository personalEvaluationRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalEvaluationSnapshot buildPersonalSnapshot(String userId, String periodId) {
        User user = userRepository.findById(userId)
                .or(() -> userRepository.findByPersonalId(userId))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED, "Mã nhân sự [" + userId + "] không tồn tại trong hệ thống IUH"));

        EvaluationPeriod period = periodService.getPeriodById(periodId);

        // Tập hợp tất cả định danh liên quan (UUID, personalId, và cặp tài khoản test giangvien <-> 01003001)
        Set<String> searchUserIds = new LinkedHashSet<>();
        searchUserIds.add(user.getId());
        if (user.getPersonalId() != null) {
            searchUserIds.add(user.getPersonalId());
        }
        if (userId != null) {
            searchUserIds.add(userId);
        }
        if ("giangvien".equalsIgnoreCase(user.getPersonalId()) || "giangvien".equalsIgnoreCase(userId)) {
            userRepository.findByPersonalId("01003001").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        } else if ("01003001".equalsIgnoreCase(user.getPersonalId()) || "01003001".equalsIgnoreCase(userId)) {
            userRepository.findByPersonalId("giangvien").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        } else if ("giangvien2".equalsIgnoreCase(user.getPersonalId()) || "giangvien2".equalsIgnoreCase(userId)) {
            userRepository.findByPersonalId("01003002").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        } else if ("01003002".equalsIgnoreCase(user.getPersonalId()) || "01003002".equalsIgnoreCase(userId)) {
            userRepository.findByPersonalId("giangvien2").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        } else if ("admin".equalsIgnoreCase(user.getPersonalId())) {
            userRepository.findByPersonalId("00000001").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        } else if ("00000001".equalsIgnoreCase(user.getPersonalId())) {
            userRepository.findByPersonalId("admin").ifPresent(u -> {
                searchUserIds.add(u.getId());
                searchUserIds.add(u.getPersonalId());
            });
        }

        // 1. Lấy danh sách xếp loại tháng từ tất cả các ID liên quan
        List<MonthlyRating> ratings = monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(searchUserIds, period.getId());
        Map<Integer, MonthlyRatingGrade> monthToGrade = new HashMap<>();
        for (MonthlyRating r : ratings) {
            if (r.getMonth() != null && r.getRating() != null) {
                monthToGrade.merge(r.getMonth(), r.getRating(), (oldG, newG) ->
                        (oldG != null && newG != null && oldG.getLevel() >= newG.getLevel()) ? oldG : newG);
            }
        }
        // Sắp xếp theo chu kỳ năm học: Tháng 8 -> 12, Tháng 1 -> 7
        List<Integer> academicMonths = List.of(8, 9, 10, 11, 12, 1, 2, 3, 4, 5, 6, 7);
        List<MonthlyRatingGrade> monthlyGrades = new ArrayList<>();
        for (int m : academicMonths) {
            if (monthToGrade.containsKey(m)) {
                monthlyGrades.add(monthToGrade.get(m));
            }
        }
        for (Map.Entry<Integer, MonthlyRatingGrade> entry : monthToGrade.entrySet()) {
            if (!academicMonths.contains(entry.getKey())) {
                monthlyGrades.add(entry.getValue());
            }
        }

        // 2. Tính kỷ luật cao nhất (Worst-case Wins)
        LocalDate startDate = period.getStartDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate endDate = period.getEndDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        List<DisciplineRecord> disciplines = new ArrayList<>();
        for (String sId : searchUserIds) {
            disciplines.addAll(disciplineRecordRepository.findActiveDisciplinesInPeriod(sId, startDate, endDate));
        }

        DisciplineSeverity maxSeverity = disciplines.stream()
                .map(DisciplineRecord::getDisciplineLevel)
                .max(Comparator.comparingInt(DisciplineSeverity::getLevel))
                .orElse(DisciplineSeverity.NONE);

        // 3. Tra cứu Sáng kiến qua bridge interface (Decoupled)
        boolean hasApprovedInnovation = searchUserIds.stream()
                .anyMatch(sId -> innovationQueryService.hasApprovedInnovation(sId, period.getAcademicYear()));

        // 4. Xác định vai trò Giảng viên hay Chuyên viên
        boolean isFaculty = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> "GIANG_VIEN".equalsIgnoreCase(r.getName()));

        // 5. Xác định mức xếp loại năm: Ưu tiên từ hồ sơ Mẫu 01 đã nộp; nếu chưa nộp, để null (chờ đánh giá chính thức từ Hội đồng)
        AnnualEvaluationRating annualRating = null;
        List<PersonalEvaluation> evals = personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), new ArrayList<>(searchUserIds));
        if (!evals.isEmpty() && evals.get(0).getSelfRating() != null) {
            annualRating = evals.get(0).getSelfRating();
        }

        // 6. Tính số tháng công tác thực tế trong năm học (workingMonths)
        int workingMonths = 12;
        if (user.getHireDate() != null) {
            LocalDate hire = user.getHireDate();
            if (hire.isAfter(endDate)) {
                workingMonths = 0;
            } else if (!hire.isAfter(startDate)) {
                workingMonths = 12;
            } else {
                workingMonths = (int) java.time.temporal.ChronoUnit.MONTHS.between(
                        hire.withDayOfMonth(1),
                        endDate.withDayOfMonth(1)
                ) + 1;
                workingMonths = Math.max(0, Math.min(12, workingMonths));
            }
        }
        // Trừ đi các tháng nghỉ thai sản / không xếp loại / nghỉ ốm dài hạn nếu có
        long nonWorkingMonths = monthlyGrades.stream()
                .filter(g -> g == MonthlyRatingGrade.NGHI_THAI_SAN || g == MonthlyRatingGrade.NGHI_OM || g == MonthlyRatingGrade.KHONG_XEP_LOAI)
                .count();
        workingMonths = Math.max(0, workingMonths - (int) nonWorkingMonths);

        return PersonalEvaluationSnapshot.builder()
                .staffId(user.getPersonalId())
                .fullName(user.getFullName())
                .annualRating(annualRating)
                .monthlyRatings(monthlyGrades)
                .maxDisciplineSeverity(maxSeverity)
                .isFacultyMember(isFaculty)
                .teachingQuotaMet(true) // Sẽ liên kết hệ thống Quản lý Đào tạo / tự kê khai
                .nckhQuotaMet(true)     // Sẽ liên kết hệ thống QLKH / tự kê khai
                .hasApprovedInnovation(hasApprovedInnovation)
                .workingMonths(workingMonths)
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

        fit.iuh.shared.entity.User user = userRepository.findById(userId)
                .or(() -> userRepository.findByPersonalId(userId))
                .orElse(null);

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
