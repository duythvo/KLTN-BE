package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.dto.response.council.CouncilProgress;
import fit.iuh.innovation.dto.response.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.DashboardStatisticsService;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link DashboardStatisticsService}; các truy vấn được gom theo lô. */
@Service
@RequiredArgsConstructor
public class DashboardStatisticsServiceImpl implements DashboardStatisticsService {
    private final InnovationRepository innovations;
    private final UserRepository users;
    private final CouncilInnovationRepository assignments;
    private final CouncilRepository councils;
    private final ReviewScoreRepository scores;
    private final fit.iuh.innovation.mapper.InnovationMapper mapper;

    @Transactional(readOnly = true)
    public DashboardStatisticsResponse statistics(
            String roundId, String departmentId, String scope) {
        Scope filter = scope(departmentId, scope);
        departmentId = filter.departmentId();
        String owner = filter.owner();
        var grouped = innovations.dashboardCounts(roundId, departmentId, owner);
        Map<InnovationStatus, Long> byStatus = new EnumMap<>(InnovationStatus.class);
        Map<String, long[]> facultyCounts = new LinkedHashMap<>();
        Map<String, String> facultyNames = new HashMap<>();
        long total = 0, submitted = 0, tracking = 0;
        Map<InnovationStatus, Long> scored = new EnumMap<>(InnovationStatus.class);
        for (Object[] row : grouped) {
            String id = (String) row[0];
            String name = (String) row[1];
            InnovationStatus status = (InnovationStatus) row[2];
            boolean isScore = (Boolean) row[3];
            long count = (Long) row[4];
            total += count;
            byStatus.merge(status, count, Long::sum);
            if (status == InnovationStatus.DRAFT) continue;
            submitted += count;
            if (!isScore) {
                tracking += count;
                continue;
            }
            scored.merge(status, count, Long::sum);
            String key = id == null ? "unassigned" : id;
            facultyNames.put(key, name == null ? "Chưa có khoa" : name);
            long[] counts = facultyCounts.computeIfAbsent(key, k -> new long[3]);
            if (status == InnovationStatus.KHOA_REJECTED) counts[1] += count;
            else if (status == InnovationStatus.SUBMITTED
                    || status == InnovationStatus.PENDING_KHOA_REVIEW) counts[2] += count;
            else counts[0] += count;
        }
        // Dùng lại quy tắc chấm để tính kết quả tạm cấp Khoa; mọi truy vấn đều theo lô.
        var pending = assignments.findPendingForDashboard(roundId, departmentId, owner);
        Map<String, List<ReviewScore>> scoreGroups = Map.of();
        if (!pending.isEmpty()) {
            List<String> ids =
                    pending.stream().map(ci -> ci.getCouncil().getId()).distinct().toList();
            councils.findWithMembersByIds(ids);
            scoreGroups =
                    scores.findForProgress(ids).stream()
                            .collect(Collectors.groupingBy(s -> s.getInnovation().getId()));
        }
        Set<String> provisional = new HashSet<>();
        Set<String> processed = new HashSet<>();
        for (var assignment : pending) {
            var idea = assignment.getInnovation();
            if (!processed.add(idea.getId())) continue;
            String id =
                    idea.getUser().getDepartment() == null
                            ? "unassigned"
                            : idea.getUser().getDepartment().getId();
            var result =
                    CouncilProgress.calculate(
                            assignment.getCouncil(),
                            List.of(assignment),
                            scoreGroups.getOrDefault(idea.getId(), List.of()));
            long[] counts = facultyCounts.get(id);
            if (counts != null && (result.passed() > 0 || result.rejected() > 0)) {
                counts[2]--;
                counts[0] += result.passed();
                counts[1] += result.rejected();
                provisional.add(id);
            }
        }
        long khoa = count(scored, InnovationStatus.SUBMITTED, InnovationStatus.PENDING_KHOA_REVIEW);
        long truong =
                count(
                        scored,
                        InnovationStatus.KHOA_APPROVED,
                        InnovationStatus.PENDING_TRUONG_REVIEW);
        long awaitingPublication = count(scored, InnovationStatus.TRUONG_APPROVED);
        long approved = count(scored, InnovationStatus.FINAL_APPROVED);
        long rejected =
                count(scored, InnovationStatus.KHOA_REJECTED, InnovationStatus.TRUONG_REJECTED);
        // Nhãn trùng nhãn trạng thái sáng kiến ở FE (features/innovations/status.ts)
        List<DashboardStatisticsResponse.Stage> stages =
                List.of(
                        stage(
                                "khoa",
                                "Chờ Khoa duyệt",
                                khoa,
                                InnovationStatus.SUBMITTED,
                                InnovationStatus.PENDING_KHOA_REVIEW),
                        stage(
                                "truong",
                                "Chờ Trường duyệt",
                                truong,
                                InnovationStatus.KHOA_APPROVED,
                                InnovationStatus.PENDING_TRUONG_REVIEW),
                        stage(
                                "truong-approved",
                                "Chờ công nhận",
                                awaitingPublication,
                                InnovationStatus.TRUONG_APPROVED),
                        stage(
                                "recognized",
                                "Đã công nhận",
                                approved,
                                InnovationStatus.FINAL_APPROVED),
                        stage(
                                "khoa-rejected",
                                "Khoa từ chối",
                                count(scored, InnovationStatus.KHOA_REJECTED),
                                InnovationStatus.KHOA_REJECTED),
                        stage(
                                "truong-rejected",
                                "Trường từ chối",
                                count(scored, InnovationStatus.TRUONG_REJECTED),
                                InnovationStatus.TRUONG_REJECTED));
        var faculties =
                facultyCounts.entrySet().stream()
                        .map(
                                e ->
                                        new DashboardStatisticsResponse.Faculty(
                                                e.getKey(),
                                                facultyNames.get(e.getKey()),
                                                e.getValue()[0],
                                                e.getValue()[1],
                                                e.getValue()[2],
                                                provisional.contains(e.getKey())))
                        .sorted(Comparator.comparing(DashboardStatisticsResponse.Faculty::name))
                        .toList();
        final long denominator = total;
        var ratios =
                byStatus.entrySet().stream()
                        .map(
                                e ->
                                        new InnovationStatisticsResponse.StatusRatio(
                                                e.getKey().name(),
                                                e.getValue(),
                                                denominator == 0
                                                        ? 0
                                                        : Math.round(
                                                                        e.getValue()
                                                                                * 10000.0
                                                                                / denominator)
                                                                / 100.0))
                        .toList();
        return new DashboardStatisticsResponse(
                total,
                submitted,
                approved,
                khoa,
                truong,
                khoa + truong + awaitingPublication,
                rejected,
                tracking,
                stages,
                faculties,
                ratios,
                monthly(roundId, departmentId, owner));
    }

    /**
     * Số sáng kiến đã nộp (khác nháp) theo tháng trong 12 tháng gần nhất, cũ nhất trước, kể cả
     * tháng không có bài.
     */
    private List<InnovationStatisticsResponse.MonthlyCount> monthly(
            String roundId, String departmentId, String owner) {
        var zone = java.time.ZoneId.systemDefault();
        var first = java.time.YearMonth.now(zone).minusMonths(11);
        var since = Date.from(first.atDay(1).atStartOfDay(zone).toInstant());
        Map<java.time.YearMonth, Long> counts = new LinkedHashMap<>();
        for (int i = 0; i < 12; i++) counts.put(first.plusMonths(i), 0L);
        for (Date created :
                innovations.dashboardCreatedSince(since, roundId, departmentId, owner)) {
            if (created == null) continue;
            counts.computeIfPresent(
                    java.time.YearMonth.from(created.toInstant().atZone(zone)), (k, v) -> v + 1);
        }
        return counts.entrySet().stream()
                .map(
                        e ->
                                new InnovationStatisticsResponse.MonthlyCount(
                                        e.getKey().toString(), e.getValue()))
                .toList();
    }

    /**
     * Phạm vi đã xác định: lọc theo khoa ({@code departmentId}) hoặc theo người sở hữu ({@code
     * owner}).
     */
    private record Scope(String departmentId, String owner) {}

    /**
     * Xác định và kiểm tra phạm vi xem; quản trị khoa chỉ xem được khoa mình, Admin không thuộc
     * khoa nào thì phạm vi Khoa chuyển thành toàn trường.
     */
    private Scope scope(String departmentId, String scope) {
        var user =
                users.findByPersonalId(
                                SecurityContextHolder.getContext().getAuthentication().getName())
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        // quyền theo token (ADMIN bao gồm mọi vai trò);
        // admin không thuộc khoa nào → xem toàn trường
        boolean admin = fit.iuh.shared.security.CurrentRoles.isAdmin();
        boolean global =
                admin
                        || fit.iuh.shared.security.CurrentRoles.has(
                                PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
        boolean faculty =
                fit.iuh.shared.security.CurrentRoles.has(PredefinedRole.QUAN_TRI_VIEN_KHOA);
        String selected =
                scope == null ? (global ? "GLOBAL" : faculty ? "FACULTY" : "PERSONAL") : scope;
        if ("FACULTY".equals(selected) && admin && user.getDepartment() == null)
            selected = "GLOBAL";
        String owner = null;
        switch (selected) {
            case "GLOBAL" -> {
                if (!global) throw new AppException(ErrorCode.UNAUTHORIZED);
            }
            case "FACULTY" -> {
                if (!faculty && !global || user.getDepartment() == null)
                    throw new AppException(ErrorCode.UNAUTHORIZED);
                String ownDepartment = user.getDepartment().getId();
                if (departmentId != null && !departmentId.equals(ownDepartment))
                    throw new AppException(ErrorCode.UNAUTHORIZED);
                departmentId = ownDepartment;
            }
            case "PERSONAL" -> {
                owner = user.getId();
                departmentId = null;
            }
            default -> throw new AppException(ErrorCode.INVALID_KEY);
        }
        return new Scope(departmentId, owner);
    }

    @Transactional(readOnly = true)
    public fit.iuh.shared.dto.response.PageResponse<InnovationResponse> records(
            String roundId,
            String departmentId,
            String requestedScope,
            String stage,
            String keyword,
            org.springframework.data.domain.Pageable pageable) {
        Scope filter = scope(departmentId, requestedScope);
        List<InnovationStatus> statuses =
                switch (stage) {
                    case "faculty" ->
                            Arrays.stream(InnovationStatus.values())
                                    .filter(s -> s != InnovationStatus.DRAFT)
                                    .toList();
                    case "khoa" ->
                            List.of(
                                    InnovationStatus.SUBMITTED,
                                    InnovationStatus.PENDING_KHOA_REVIEW);
                    case "truong" ->
                            List.of(
                                    InnovationStatus.KHOA_APPROVED,
                                    InnovationStatus.PENDING_TRUONG_REVIEW,
                                    InnovationStatus.TRUONG_APPROVED);
                    case "recognized" -> List.of(InnovationStatus.FINAL_APPROVED);
                    case "khoa-rejected" -> List.of(InnovationStatus.KHOA_REJECTED);
                    case "truong-rejected" -> List.of(InnovationStatus.TRUONG_REJECTED);
                    default -> throw new AppException(ErrorCode.INVALID_KEY);
                };
        return fit.iuh.shared.dto.response.PageResponse.from(
                innovations
                        .dashboardRecords(
                                roundId,
                                filter.departmentId(),
                                filter.owner(),
                                statuses,
                                keyword,
                                pageable)
                        .map(mapper::toInnovationResponse));
    }

    /** Tổng số sáng kiến của các trạng thái cho trước. */
    private static long count(Map<InnovationStatus, Long> data, InnovationStatus... statuses) {
        return Arrays.stream(statuses).mapToLong(s -> data.getOrDefault(s, 0L)).sum();
    }

    /** Một ô số liệu theo giai đoạn: khóa, nhãn, số lượng và các trạng thái thuộc giai đoạn. */
    private static DashboardStatisticsResponse.Stage stage(
            String key, String label, long count, InnovationStatus... statuses) {
        return new DashboardStatisticsResponse.Stage(
                key, label, count, Arrays.stream(statuses).map(Enum::name).toList());
    }
}
