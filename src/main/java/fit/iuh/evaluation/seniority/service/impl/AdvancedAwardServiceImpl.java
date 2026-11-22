package fit.iuh.evaluation.seniority.service.impl;

import fit.iuh.evaluation.seniority.dto.AdvancedAwardCheckResultDto;
import fit.iuh.evaluation.seniority.dto.HistoricalAwardDto;
import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.entity.HistoricalAward;
import fit.iuh.evaluation.seniority.entity.ServicePeriod;
import fit.iuh.evaluation.seniority.entity.enums.AdvancedAwardType;
import fit.iuh.evaluation.seniority.repository.HistoricalAwardRepository;
import fit.iuh.evaluation.seniority.repository.ServicePeriodRepository;
import fit.iuh.evaluation.seniority.service.AdvancedAwardService;
import fit.iuh.evaluation.seniority.service.SeniorityService;
import fit.iuh.evaluation.seniority.util.SeniorityCalculationHelper;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class AdvancedAwardServiceImpl implements AdvancedAwardService {

    HistoricalAwardRepository historicalAwardRepository;
    ServicePeriodRepository servicePeriodRepository;
    SeniorityService seniorityService;
    UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public AdvancedAwardCheckResultDto evaluateAdvancedAwards(String userIdentifier, String currentAcademicYear) {
        User user = findUser(userIdentifier);
        if (currentAcademicYear == null || currentAcademicYear.isBlank()) {
            currentAcademicYear = "2026-2027";
        }

        List<HistoricalAward> history = historicalAwardRepository.findByUserIdOrderByAcademicYearAsc(user.getId());
        if (history.isEmpty() && user.getPersonalId() != null) {
            history = historicalAwardRepository.findByPersonalIdOrderByAcademicYearAsc(user.getPersonalId());
        }

        // Tính thâm niên Kỷ niệm chương bằng Interval Union Helper
        SeniorityCalculationResultDto seniority = seniorityService.calculateSeniority(user.getId(), LocalDate.now());
        return evaluate(user, history, seniority, currentAcademicYear);
    }

    private AdvancedAwardCheckResultDto evaluate(User user, List<HistoricalAward> history,
                                                 SeniorityCalculationResultDto seniority, String currentAcademicYear) {
        String deptName = user.getDepartment() != null ? user.getDepartment().getDepartmentName() : "";

        // 1. Kiểm tra Chiến sĩ thi đua Bộ Công Thương (TITLE_CSTDBCT - Mẫu 07)
        // Điều kiện: Đạt CSTĐCS 3 năm liên tục gần nhất + Có sáng kiến cấp Bộ/Tỉnh hoặc Đề tài cấp Bộ
        List<String> cstdcsYears = history.stream()
                .filter(h -> h.getAwardType() == AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                .map(HistoricalAward::getAcademicYear)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        boolean hasMinistryInitiative = history.stream()
                .anyMatch(h -> Boolean.TRUE.equals(h.getHasInitiative()) &&
                        ("BO".equalsIgnoreCase(h.getInitiativeLevel()) || "TINH".equalsIgnoreCase(h.getInitiativeLevel()) || "TOAN_QUOC".equalsIgnoreCase(h.getInitiativeLevel())));

        boolean eligibleCsttBo = cstdcsYears.size() >= 3 && hasMinistryInitiative;
        String csttBoReason;
        if (eligibleCsttBo) {
            csttBoReason = String.format("ĐỦ ĐIỀU KIỆN: Đạt CSTĐCS %d năm liên tục (%s) và có Sáng kiến cấp Bộ.",
                    cstdcsYears.size(), String.join(", ", cstdcsYears));
        } else if (cstdcsYears.size() < 3) {
            csttBoReason = String.format("CHƯA ĐỦ ĐIỀU KIỆN: Mới đạt CSTĐCS %d/3 năm liên tục.", cstdcsYears.size());
        } else {
            csttBoReason = "CHƯA ĐỦ ĐIỀU KIỆN: Đã có đủ 3 năm CSTĐCS nhưng chưa có Sáng kiến/Đề tài NCKH cấp Bộ hoặc bài báo Q1/Q2.";
        }

        // 2. Bằng khen Bộ Công Thương (TITLE_BK_BCT - Mẫu 09)
        // Điều kiện: 2 năm liên tục HTXSNV (hoặc 2 năm liên tục CSTĐCS)
        List<String> htxsnvYears = history.stream()
                .filter(h -> h.getAwardType() == AdvancedAwardType.HOAN_THANH_XUAT_SAC_NHIEM_VU ||
                             h.getAwardType() == AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                .map(HistoricalAward::getAcademicYear)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        boolean eligibleBkBct = htxsnvYears.size() >= 2;
        String bkBctReason = eligibleBkBct
                ? String.format("ĐỦ ĐIỀU KIỆN: Đạt HTXSNV/CSTĐCS %d năm liên tục (%s).", htxsnvYears.size(), String.join(", ", htxsnvYears))
                : String.format("CHƯA ĐỦ ĐIỀU KIỆN: Mới có %d/2 năm liên tục HTXSNV.", htxsnvYears.size());

        // 3. Bằng khen Thủ tướng Chính phủ (TITLE_BK_TTCP - Mẫu 11)
        // Điều kiện: 5 năm liên tục HTTNV trở lên + có ít nhất 3 lần đạt CSTĐCS trong giai đoạn đó
        List<String> goodOrBetterYears = history.stream()
                .filter(h -> h.getAwardType() == AdvancedAwardType.HOAN_THANH_TOT_NHIEM_VU ||
                             h.getAwardType() == AdvancedAwardType.HOAN_THANH_XUAT_SAC_NHIEM_VU ||
                             h.getAwardType() == AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                .map(HistoricalAward::getAcademicYear)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        int cstdcsCount = cstdcsYears.size();
        boolean eligibleBkttcp = goodOrBetterYears.size() >= 5 && cstdcsCount >= 3;
        String bkttcpReason;
        if (eligibleBkttcp) {
            bkttcpReason = String.format("ĐỦ ĐIỀU KIỆN: %d năm liên tục HTTNV trở lên và có %d lần đạt CSTĐCS.",
                    goodOrBetterYears.size(), cstdcsCount);
        } else if (goodOrBetterYears.size() < 5) {
            bkttcpReason = String.format("CHƯA ĐỦ ĐIỀU KIỆN: Mới có %d/5 năm liên tục HTTNV trở lên.", goodOrBetterYears.size());
        } else {
            bkttcpReason = String.format("CHƯA ĐỦ ĐIỀU KIỆN: Đủ 5 năm HTTNV nhưng mới có %d/3 lần đạt CSTĐCS.", cstdcsCount);
        }

        // 4. Chiến sĩ thi đua toàn quốc (TITLE_CSTDTQ - Mẫu 08)
        // Điều kiện: 2 lần liên tục đạt Chiến sĩ thi đua cấp Bộ
        long cstdBoCount = history.stream()
                .filter(h -> h.getAwardType() == AdvancedAwardType.CHIEN_SI_THI_DUA_BO)
                .count();

        boolean eligibleCstdTq = cstdBoCount >= 2;
        String cstdTqReason = eligibleCstdTq
                ? String.format("ĐỦ ĐIỀU KIỆN: Đã đạt danh hiệu CSTĐ cấp Bộ %d lần liên tục.", cstdBoCount)
                : String.format("CHƯA ĐỦ ĐIỀU KIỆN: Cần 2 lần liên tục đạt CSTĐ cấp Bộ (hiện có: %d lần).", cstdBoCount);

        return AdvancedAwardCheckResultDto.builder()
                .userId(user.getId())
                .personalId(user.getPersonalId())
                .fullName(user.getFullName())
                .departmentName(deptName)
                .targetAcademicYear(currentAcademicYear)
                .eligibleCsttBoCongThuong(eligibleCsttBo)
                .csttBoReason(csttBoReason)
                .consecutiveCstdcsYears(cstdcsYears)
                .hasMinistryLevelInitiative(hasMinistryInitiative)
                .eligibleBangKhenBo(eligibleBkBct)
                .bangKhenBoReason(bkBctReason)
                .consecutiveHtxsnvYears(htxsnvYears)
                .eligibleBangKhenThuTuong(eligibleBkttcp)
                .bangKhenThuTuongReason(bkttcpReason)
                .consecutiveGoodYearsCount(goodOrBetterYears.size())
                .cstdcsCountInPeriod(cstdcsCount)
                .eligibleCstdToanQuoc(eligibleCstdTq)
                .cstdToanQuocReason(cstdTqReason)
                .seniorityResult(seniority)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdvancedAwardCheckResultDto> getAllEligibleCandidates(String currentAcademicYear) {
        if (currentAcademicYear == null || currentAcademicYear.isBlank()) {
            currentAcademicYear = "2026-2027";
        }

        List<User> users = userRepository.findAll();
        List<AdvancedAwardCheckResultDto> results = new ArrayList<>();

        // Nạp lịch sử khen thưởng + giai đoạn công tác của mọi người trong 2 query thay vì 4–8 query mỗi người
        List<HistoricalAward> allAwards = historicalAwardRepository.findAll(Sort.by("academicYear"));
        Map<String, List<HistoricalAward>> awardsByUser = groupBy(allAwards, HistoricalAward::getUserId);
        Map<String, List<HistoricalAward>> awardsByPersonal = groupBy(allAwards, HistoricalAward::getPersonalId);
        List<ServicePeriod> allPeriods = servicePeriodRepository.findAll(Sort.by("startDate"));
        Map<String, List<ServicePeriod>> periodsByUser = groupBy(allPeriods, ServicePeriod::getUserId);
        Map<String, List<ServicePeriod>> periodsByPersonal = groupBy(allPeriods, ServicePeriod::getPersonalId);
        LocalDate today = LocalDate.now();

        for (User u : users) {
            try {
                List<HistoricalAward> history = awardsByUser.getOrDefault(u.getId(), List.of());
                if (history.isEmpty() && u.getPersonalId() != null) history = awardsByPersonal.getOrDefault(u.getPersonalId(), List.of());
                List<ServicePeriod> periods = periodsByUser.getOrDefault(u.getId(), List.of());
                if (periods.isEmpty() && u.getPersonalId() != null) periods = periodsByPersonal.getOrDefault(u.getPersonalId(), List.of());
                // cùng phép tính với SeniorityServiceImpl.calculateSeniority, chỉ khác nguồn dữ liệu đã nạp sẵn
                SeniorityCalculationResultDto seniority = SeniorityCalculationHelper.calculateSeniority(
                        u.getId(), u.getPersonalId(), u.getFullName(),
                        u.getDepartment() != null ? u.getDepartment().getDepartmentName() : "",
                        Boolean.TRUE.equals(u.getIsHazardousJob()), periods, today);
                var evaluated = evaluate(u, history, seniority, currentAcademicYear);
                // Lọc người có ít nhất 1 danh hiệu cấp cao đủ điều kiện hoặc đủ thâm niên Kỷ niệm chương
                if (evaluated.isEligibleCsttBoCongThuong() ||
                    evaluated.isEligibleBangKhenBo() ||
                    evaluated.isEligibleBangKhenThuTuong() ||
                    evaluated.isEligibleCstdToanQuoc() ||
                    (evaluated.getSeniorityResult() != null &&
                            (evaluated.getSeniorityResult().isEligibleKyNiemChuongCongThuong() ||
                             evaluated.getSeniorityResult().isEligibleKyNiemChuongGiaoDuc()))) {
                    results.add(evaluated);
                }
            } catch (Exception e) {
                log.warn("Lỗi khi đánh giá danh hiệu cấp cao cho user {}: {}", u.getId(), e.getMessage());
            }
        }

        return results;
    }

    @Override
    @Transactional(readOnly = true)
    public List<HistoricalAwardDto> getHistoricalAwards(String userIdentifier) {
        User user = findUser(userIdentifier);
        List<HistoricalAward> awards = historicalAwardRepository.findByUserIdOrderByAcademicYearAsc(user.getId());
        if (awards.isEmpty() && user.getPersonalId() != null) {
            awards = historicalAwardRepository.findByPersonalIdOrderByAcademicYearAsc(user.getPersonalId());
        }
        return awards.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public HistoricalAwardDto addHistoricalAward(HistoricalAwardDto dto, String actorId) {
        User user = findUser(dto.getUserId() != null ? dto.getUserId() : dto.getPersonalId());

        HistoricalAward award = HistoricalAward.builder()
                .userId(user.getId())
                .personalId(user.getPersonalId())
                .academicYear(dto.getAcademicYear())
                .awardType(dto.getAwardType())
                .decisionNumber(dto.getDecisionNumber())
                .decisionDate(dto.getDecisionDate() != null && !dto.getDecisionDate().isBlank() ? LocalDate.parse(dto.getDecisionDate()) : null)
                .awardedBy(dto.getAwardedBy())
                .hasInitiative(Boolean.TRUE.equals(dto.getHasInitiative()))
                .initiativeName(dto.getInitiativeName())
                .initiativeLevel(dto.getInitiativeLevel())
                .notes(dto.getNotes())
                .createdAt(new Date())
                .build();

        HistoricalAward saved = historicalAwardRepository.save(award);


        return toDto(saved);
    }

    @Override
    @Transactional
    public void deleteHistoricalAward(String id, String actorId) {
        historicalAwardRepository.deleteById(id);
    }

    @Override
    @Transactional
    public void seedSampleHistoricalAwards(String userIdentifier, String actorId) {
        User user = findUser(userIdentifier);
        historicalAwardRepository.deleteByUserId(user.getId());

        // Tạo chuỗi thành tích xuất sắc 5 năm liên tục cho TS. Nguyễn Văn Giảng:
        // 2022-2023: HTXSNV + CSTĐCS
        // 2023-2024: HTXSNV + CSTĐCS
        // 2024-2025: HTXSNV + CSTĐCS + Sáng kiến cấp Bộ
        // 2025-2026: HTXSNV + CSTĐCS
        // 2026-2027: HTXSNV + CSTĐCS
        List<HistoricalAward> awards = List.of(
                HistoricalAward.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .academicYear("2022-2023")
                        .awardType(AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                        .decisionNumber("QĐ-142/ĐHCN-TĐKT")
                        .decisionDate(LocalDate.of(2023, 7, 15))
                        .awardedBy("Hiệu trưởng Trường ĐH Công nghiệp TP.HCM")
                        .hasInitiative(true)
                        .initiativeName("Cải tiến quy trình kiểm thử phần mềm tự động trong môn học Thực hành")
                        .initiativeLevel("TRUONG")
                        .notes("Đạt danh hiệu CSTĐCS năm học 2022-2023")
                        .build(),
                HistoricalAward.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .academicYear("2023-2024")
                        .awardType(AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                        .decisionNumber("QĐ-210/ĐHCN-TĐKT")
                        .decisionDate(LocalDate.of(2024, 7, 20))
                        .awardedBy("Hiệu trưởng Trường ĐH Công nghiệp TP.HCM")
                        .hasInitiative(true)
                        .initiativeName("Hệ thống quản lý dữ liệu kiểm định chất lượng chương trình đào tạo ABET")
                        .initiativeLevel("TRUONG")
                        .notes("Đạt danh hiệu CSTĐCS năm học 2023-2024")
                        .build(),
                HistoricalAward.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .academicYear("2024-2025")
                        .awardType(AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                        .decisionNumber("QĐ-305/ĐHCN-TĐKT")
                        .decisionDate(LocalDate.of(2025, 7, 18))
                        .awardedBy("Hiệu trưởng Trường ĐH Công nghiệp TP.HCM")
                        .hasInitiative(true)
                        .initiativeName("Nền tảng thi đua khen thưởng số và đánh giá viên chức trực tuyến IUH-EES")
                        .initiativeLevel("BO")
                        .notes("Đạt CSTĐCS và Sáng kiến cấp Bộ Công Thương")
                        .build(),
                HistoricalAward.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .academicYear("2025-2026")
                        .awardType(AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                        .decisionNumber("QĐ-389/ĐHCN-TĐKT")
                        .decisionDate(LocalDate.of(2026, 7, 22))
                        .awardedBy("Hiệu trưởng Trường ĐH Công nghiệp TP.HCM")
                        .hasInitiative(true)
                        .initiativeName("Ứng dụng AI hỗ trợ chấm điểm và phân loại minh chứng học thuật")
                        .initiativeLevel("TRUONG")
                        .notes("Đạt danh hiệu CSTĐCS năm học 2025-2026")
                        .build(),
                HistoricalAward.builder()
                        .userId(user.getId())
                        .personalId(user.getPersonalId())
                        .academicYear("2026-2027")
                        .awardType(AdvancedAwardType.CHIEN_SI_THI_DUA_CO_SO)
                        .decisionNumber("QĐ-450/ĐHCN-TĐKT")
                        .decisionDate(LocalDate.of(2026, 11, 5))
                        .awardedBy("Hội đồng TĐ-KT cấp Trường")
                        .hasInitiative(true)
                        .initiativeName("Giải pháp bỏ phiếu kín điện tử bảo mật ẩn danh vật lý theo ADR-010")
                        .initiativeLevel("BO")
                        .notes("Trúng cử bỏ phiếu kín điện tử với tỷ lệ 93.33%")
                        .build()
        );

        historicalAwardRepository.saveAll(awards);

    }

    private static <T> Map<String, List<T>> groupBy(List<T> rows, java.util.function.Function<T, String> key) {
        Map<String, List<T>> map = new HashMap<>();
        for (T row : rows) {
            String k = key.apply(row);
            if (k != null) map.computeIfAbsent(k, x -> new ArrayList<>()).add(row);
        }
        return map;
    }

    private User findUser(String identifier) {
        return userRepository.findById(identifier)
                .or(() -> userRepository.findByPersonalId(identifier))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED, "Không tìm thấy người dùng: " + identifier));
    }

    private HistoricalAwardDto toDto(HistoricalAward a) {
        return HistoricalAwardDto.builder()
                .id(a.getId())
                .userId(a.getUserId())
                .personalId(a.getPersonalId())
                .academicYear(a.getAcademicYear())
                .awardType(a.getAwardType())
                .decisionNumber(a.getDecisionNumber())
                .decisionDate(a.getDecisionDate() != null ? a.getDecisionDate().toString() : null)
                .awardedBy(a.getAwardedBy())
                .hasInitiative(a.getHasInitiative())
                .initiativeName(a.getInitiativeName())
                .initiativeLevel(a.getInitiativeLevel())
                .notes(a.getNotes())
                .build();
    }
}
