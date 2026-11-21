package fit.iuh.evaluation.service.impl;

import fit.iuh.evaluation.dto.MonthlyRatingItemDto;
import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.EligibilityEngine;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.AwardTitle;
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
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class EvaluationEligibilityServiceImpl implements EvaluationEligibilityService {

    /** Năm học IUH: Tháng 8 → Tháng 7 năm sau. */
    static final List<Integer> ACADEMIC_MONTHS = List.of(8, 9, 10, 11, 12, 1, 2, 3, 4, 5, 6, 7);

    UserRepository userRepository;
    EvaluationPeriodService periodService;
    RuleSetService ruleSetService;
    MonthlyRatingRepository monthlyRatingRepository;
    DisciplineRecordRepository disciplineRecordRepository;
    InnovationQueryService innovationQueryService;
    PersonalEvaluationRepository personalEvaluationRepository;

    /** Snapshot cho engine + lưới 12 tháng cho giao diện, dựng chung từ một lần truy vấn. */
    private record PersonalContext(User user, PersonalEvaluationSnapshot snapshot, List<MonthlyRatingItemDto> grid,
                                   List<InnovationQueryService.ApprovedInnovation> innovations) {
    }

    @Override
    @Transactional(readOnly = true)
    public PersonalEvaluationSnapshot buildPersonalSnapshot(String userId, String periodId) {
        return loadContext(userId, periodId).snapshot();
    }

    private PersonalContext loadContext(String userId, String periodId) {
        PersonalContext ctx = loadContexts(List.of(userId), periodId).get(userId);
        if (ctx == null) throw new AppException(ErrorCode.USER_NOT_EXISTED, "Mã nhân sự [" + userId + "] không tồn tại trong hệ thống IUH");
        return ctx;
    }

    /** Dữ liệu đã nạp một lượt cho cả danh sách — dựng từng người trong bộ nhớ. */
    private record Bulk(List<MonthlyRating> ratings, List<DisciplineRecord> disciplines,
                        Map<String, List<InnovationQueryService.ApprovedInnovation>> innovations, List<PersonalEvaluation> evals) {}

    /**
     * Nạp cho nhiều người một lượt: tài khoản, điểm tháng, kỷ luật, sáng kiến, hồ sơ — mỗi loại 1 truy vấn
     * (trước đây ~12 truy vấn / người → trang họp cả khoa ~11 giây với DB ở xa).
     */
    private Map<String, PersonalContext> loadContexts(java.util.Collection<String> userKeys, String periodId) {
        EvaluationPeriod period = periodService.getPeriodById(periodId);
        List<String> keys = userKeys.stream().filter(java.util.Objects::nonNull).distinct().toList();
        Map<String, PersonalContext> out = new java.util.LinkedHashMap<>();
        if (keys.isEmpty()) return out;
        List<User> users = userRepository.findWithRolesByIdOrPersonalIdIn(keys);
        Map<String, User> userByKey = new HashMap<>();
        for (String k : keys) {
            users.stream().filter(u -> k.equals(u.getId())).findFirst()
                    .or(() -> users.stream().filter(u -> k.equals(u.getPersonalId())).findFirst())
                    .ifPresent(u -> userByKey.put(k, u));
        }
        Map<String, Set<String>> related = new HashMap<>();
        Set<String> allIds = new LinkedHashSet<>();
        userByKey.forEach((k, u) -> { Set<String> ids = resolveRelatedIds(u, k); related.put(k, ids); allIds.addAll(ids); });
        if (allIds.isEmpty()) return out;

        LocalDate start = toLocalDate(period.getStartDate());
        LocalDate end = toLocalDate(period.getEndDate());
        YearMonth julyMonth = YearMonth.of(academicStartYear(period, start) + 1, 7);
        LocalDate from = start.isBefore(julyMonth.atDay(1)) ? start : julyMonth.atDay(1);
        LocalDate to = end.isAfter(julyMonth.atEndOfMonth()) ? end : julyMonth.atEndOfMonth();
        Bulk bulk = new Bulk(
                monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(allIds, period.getId()),
                disciplineRecordRepository.findActiveDisciplinesForUsersInPeriod(new ArrayList<>(allIds), from, to),
                innovationQueryService.findApprovedInnovationsFor(allIds, period.getAcademicYear()),
                personalEvaluationRepository.findByPeriodIdAndUserIdIn(period.getId(), new ArrayList<>(allIds)));
        for (String k : keys) {
            User user = userByKey.get(k);
            if (user != null) out.put(k, buildContext(user, period, related.get(k), bulk));
        }
        return out;
    }

    /** Quyết định kỷ luật có hiệu lực giao với khoảng [s, e] — cùng điều kiện truy vấn findActiveDisciplinesInPeriod. */
    private static boolean overlaps(DisciplineRecord d, LocalDate s, LocalDate e) {
        return d.getEffectiveFrom() != null && !d.getEffectiveFrom().isAfter(e) && (d.getEffectiveTo() == null || !d.getEffectiveTo().isBefore(s));
    }

    private PersonalContext buildContext(User user, EvaluationPeriod period, Set<String> searchUserIds, Bulk bulk) {
        List<DisciplineRecord> userDisciplines = bulk.disciplines().stream().filter(d -> searchUserIds.contains(d.getUserId())).toList();

        // 1. Kết quả bình xét tháng (lấy mức tốt nhất nếu trùng tháng giữa các định danh liên quan)
        List<MonthlyRating> ratings = bulk.ratings().stream().filter(r -> searchUserIds.contains(r.getUserId())).toList();
        Map<Integer, MonthlyRatingGrade> monthToGrade = new HashMap<>();
        for (MonthlyRating r : ratings) {
            if (r.getMonth() != null && r.getRating() != null) {
                monthToGrade.merge(r.getMonth(), r.getRating(),
                        (oldG, newG) -> oldG.getLevel() >= newG.getLevel() ? oldG : newG);
            }
        }

        // 2. Lưới 12 tháng T8 → T7, thời gian làm việc và số tháng chưa có kết quả
        LocalDate startDate = toLocalDate(period.getStartDate());
        LocalDate endDate = toLocalDate(period.getEndDate());
        int startYear = academicStartYear(period, startDate);
        YearMonth hireMonth = user.getHireDate() != null ? YearMonth.from(user.getHireDate()) : null;

        // Tháng 7 (tháng cuối năm học) thường chưa có điểm lúc kê khai / bình xét: tạm tính A nếu trong tháng 7
        // không có quyết định kỷ luật (quyết định của người dùng 2026-11-21). Các tháng T8 → T6 phải có điểm thật.
        YearMonth july = YearMonth.of(startYear + 1, 7);
        boolean julyDiscipline = userDisciplines.stream().anyMatch(d -> overlaps(d, july.atDay(1), july.atEndOfMonth()));

        List<MonthlyRatingItemDto> grid = new ArrayList<>();
        List<MonthlyRatingGrade> monthlyGrades = new ArrayList<>();
        int workingMonths = 0;
        int missingMonths = 0;
        for (int m : ACADEMIC_MONTHS) {
            int year = m >= 8 ? startYear : startYear + 1;
            boolean employed = hireMonth == null || !YearMonth.of(year, m).isBefore(hireMonth);
            MonthlyRatingGrade grade = monthToGrade.get(m);
            boolean provisional = m == 7 && grade == null && employed && !julyDiscipline;
            if (provisional) grade = MonthlyRatingGrade.A;
            grid.add(MonthlyRatingItemDto.builder().month(m).year(year).grade(grade).employed(employed)
                    .provisional(provisional).build());
            // Chỉ tháng thuộc thời gian làm việc mới được xét: điểm của tháng trước ngày tuyển dụng (nếu tệp nạp có)
            // vẫn hiện trên lưới (employed = false) nhưng không đưa vào engine CV 882.
            if (grade != null && employed) {
                monthlyGrades.add(grade);
            }
            if (employed) {
                workingMonths++;
                if (grade == null) {
                    missingMonths++;
                }
            }
        }
        // CV 882 tr.5: "mới tuyển dụng" — ngày tuyển dụng nằm sau ngày bắt đầu năm học
        boolean newHire = user.getHireDate() != null && user.getHireDate().isAfter(startDate);

        // 3. Kỷ luật cao nhất trong năm học (Worst-case Wins)
        List<DisciplineRecord> disciplines = userDisciplines.stream().filter(d -> overlaps(d, startDate, endDate)).toList();
        DisciplineSeverity maxSeverity = disciplines.stream()
                .map(DisciplineRecord::getDisciplineLevel)
                .max(Comparator.comparingInt(DisciplineSeverity::getLevel))
                .orElse(DisciplineSeverity.NONE);

        // 4. Sáng kiến được Hội đồng sáng kiến Nhà trường công nhận trong năm học — tác giả chính hoặc đồng tác giả
        Map<String, InnovationQueryService.ApprovedInnovation> innovationById = new java.util.LinkedHashMap<>();
        for (String sId : searchUserIds) {
            bulk.innovations().getOrDefault(sId, List.of()).forEach(i -> innovationById.putIfAbsent(i.id(), i));
        }
        List<InnovationQueryService.ApprovedInnovation> innovations = List.copyOf(innovationById.values());
        boolean hasApprovedInnovation = !innovations.isEmpty();

        // 5. Giảng viên hay chuyên viên
        boolean isFaculty = user.getRoles() != null && user.getRoles().stream()
                .anyMatch(r -> "GIANG_VIEN".equalsIgnoreCase(r.getName()));

        // 6. Mức xếp loại năm: từ hồ sơ tự đánh giá; null nếu chưa có
        AnnualEvaluationRating annualRating = null;
        List<PersonalEvaluation> evals = bulk.evals().stream().filter(ev -> searchUserIds.contains(ev.getUserId())).toList();
        if (!evals.isEmpty() && evals.get(0).getSelfRating() != null) {
            annualRating = evals.get(0).getSelfRating();
        }

        PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                .staffId(user.getPersonalId())
                .fullName(user.getFullName())
                .annualRating(annualRating)
                .monthlyRatings(monthlyGrades)
                .maxDisciplineSeverity(maxSeverity)
                .isFacultyMember(isFaculty)
                .teachingQuotaMet(true) // Ngoài phạm vi: chưa liên kết hệ thống Quản lý Đào tạo
                .nckhQuotaMet(true)     // Ngoài phạm vi: chưa liên kết hệ thống QLKH
                .hasApprovedInnovation(hasApprovedInnovation)
                .workingMonths(workingMonths)
                .missingMonths(missingMonths)
                .newHire(newHire)
                .build();
        return new PersonalContext(user, snapshot, grid, innovations);
    }

    /** Các định danh của cán bộ (UUID và mã nhân sự) — điểm tháng / kỷ luật có thể lưu theo một trong hai. */
    private Set<String> resolveRelatedIds(User user, String userId) {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(user.getId());
        if (user.getPersonalId() != null) {
            ids.add(user.getPersonalId());
        }
        if (userId != null) {
            ids.add(userId);
        }
        return ids;
    }

    private static LocalDate toLocalDate(java.util.Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** Năm bắt đầu của năm học: ưu tiên chuỗi "2026-2027", nếu không đọc được thì suy từ ngày bắt đầu đợt. */
    private static int academicStartYear(EvaluationPeriod period, LocalDate startDate) {
        String ay = period.getAcademicYear();
        if (ay != null && ay.length() >= 4) {
            try {
                return Integer.parseInt(ay.substring(0, 4));
            } catch (NumberFormatException ignored) {
                // fallback bên dưới
            }
        }
        return startDate.getMonthValue() >= 8 ? startDate.getYear() : startDate.getYear() - 1;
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
    public PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId) {
        return evaluatePersonalEligibility(userId, periodId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId, AnnualEvaluationRating ratingOverride) {
        return summarize(loadContext(userId, periodId), periodId, ratingOverride, ruleSetService.getActiveRuleSetSnapshot(periodId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, PersonalEligibilitySummaryDto> evaluatePersonalEligibilityMany(String periodId, Map<String, AnnualEvaluationRating> ratingByUser) {
        RuleSetConfigSnapshot rules = ruleSetService.getActiveRuleSetSnapshot(periodId);
        Map<String, PersonalEligibilitySummaryDto> out = new java.util.LinkedHashMap<>();
        loadContexts(ratingByUser.keySet(), periodId).forEach((k, ctx) -> out.put(k, summarize(ctx, periodId, ratingByUser.get(k), rules)));
        return out;
    }

    private PersonalEligibilitySummaryDto summarize(PersonalContext ctx, String periodId, AnnualEvaluationRating ratingOverride, RuleSetConfigSnapshot rules) {
        PersonalEvaluationSnapshot snapshot = ratingOverride != null
                ? ctx.snapshot().withAnnualRating(ratingOverride)
                : ctx.snapshot();

        EligibilityResult ldtt = EligibilityEngine.evaluatePersonalLdtt(snapshot, rules);
        EligibilityResult cstdcs = EligibilityEngine.evaluatePersonalCstdcs(snapshot, rules);
        EligibilityResult gate = EligibilityEngine.evaluatePersonalLdtt(
                snapshot.withAnnualRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU), rules);

        AwardTitle highest = cstdcs.eligible() ? AwardTitle.TITLE_CSTDCS
                : ldtt.eligible() ? AwardTitle.TITLE_LDTT_CN
                : null;

        return PersonalEligibilitySummaryDto.builder()
                .userId(ctx.user().getId())
                .personalId(ctx.user().getPersonalId())
                .fullName(ctx.user().getFullName())
                .periodId(periodId)
                .snapshot(snapshot)
                .ldttResult(ldtt)
                .cstdcsResult(cstdcs)
                .highestEligibleTitle(highest)
                .emulationGateResult(gate)
                .monthlyRatings(ctx.grid())
                .approvedInnovations(ctx.innovations())
                .build();
    }
}
