package fit.iuh.innovation.service.council;

import fit.iuh.innovation.dto.request.council.CouncilPlanning.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.council.ReviewScoreRepository;
import fit.iuh.innovation.repository.council.SchoolVoteRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Nối {@link CouncilPlanner} với dữ liệu: đề xuất phương án, phân bổ sáng kiến vào các hội đồng đang hoạt động. */
@Service
@RequiredArgsConstructor
public class CouncilDistributionService {
    private final CouncilRepository councils;
    private final CouncilInnovationRepository assignments;
    private final InnovationRepository innovations;
    private final ReviewScoreRepository scores;
    private final SchoolVoteRepository votes;
    private final UserRepository users;
    private final fit.iuh.innovation.repository.council.CouncilMemberRepository members;

    // ── Đề xuất ─────────────────────────────────────────────────────────────

    public PlanResponse plan(PlanRequest request) {
        boolean school = request.level() == ReviewCouncilLevelEnum.TRUONG;
        if (!school && (request.departmentId() == null || request.departmentId().isBlank()))
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        int size = request.membersPerCouncil() == null ? 5 : request.membersPerCouncil();
        if (size < CouncilPlanner.MIN_REVIEWERS || size > 25)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mỗi hội đồng cần từ 3 đến 25 thành viên.");

        List<Innovation> pool = waiting(request.roundId(), request.level(), request.departmentId());
        Map<String, CouncilPlanner.Item> items = new LinkedHashMap<>();
        pool.forEach(i -> items.put(i.getId(), item(i)));
        Map<String, Integer> authored = CouncilPlanner.authoredCount(items.values());

        // chỉ người chưa ngồi hội đồng nào của cấp này trong đợt (mỗi người một hội đồng mỗi cấp)
        Set<String> seated = members.seatedUserIds(request.roundId(), request.level());
        List<User> all = candidates(school, request.departmentId());
        List<User> candidates = all.stream().filter(u -> !seated.contains(u.getId())).toList();
        int alreadySeated = all.size() - candidates.size();
        Set<String> chosen = request.userIds() == null || request.userIds().isEmpty() ? null : new HashSet<>(request.userIds());
        List<User> selected = chosen == null ? candidates : candidates.stream().filter(u -> chosen.contains(u.getId())).toList();
        if (selected.size() < CouncilPlanner.MIN_REVIEWERS)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Cần chọn ít nhất 3 giảng viên.");

        int suggested = CouncilPlanner.suggestedCount(items.size(), selected.size(), size,
                request.perCouncil() == null ? 10 : Math.max(1, request.perCouncil()));
        int count = request.councilCount() == null ? suggested : request.councilCount();
        if (count < 1 || count * CouncilPlanner.MIN_REVIEWERS > selected.size())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Với " + selected.size() + " giảng viên chỉ lập được tối đa "
                    + selected.size() / CouncilPlanner.MIN_REVIEWERS + " hội đồng (mỗi hội đồng ≥ 3 người).");

        // chỉ lấy đủ count × size người: ưu tiên người không có sáng kiến trong đợt (giảm xung đột); cấp Trường ưu tiên
        // tiếp người thuộc khoa có ít sáng kiến trong đợt (giảm "cùng khoa với tác giả"), rồi theo tên
        Map<String, Long> ideasPerDepartment = items.values().stream().flatMap(i -> i.authorDepartmentIds().stream())
                .collect(Collectors.groupingBy(d -> d, Collectors.counting()));
        List<CouncilPlanner.Person> people = selected.stream().map(CouncilDistributionService::person)
                .sorted(Comparator.comparingInt((CouncilPlanner.Person p) -> authored.getOrDefault(p.id(), 0))
                        .thenComparingLong(p -> school && p.departmentId() != null ? ideasPerDepartment.getOrDefault(p.departmentId(), 0L) : 0L)
                        .thenComparing(p -> Objects.toString(p.name(), "")))
                .limit((long) count * size).toList();
        List<List<CouncilPlanner.Person>> groups = CouncilPlanner.splitMembers(people, count, authored);
        List<CouncilPlanner.Slot> slots = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) slots.add(new CouncilPlanner.Slot("HD" + (i + 1), groups.get(i), List.of()));
        CouncilPlanner.Result result = CouncilPlanner.assign(slots, new ArrayList<>(items.values()), school);
        Map<String, Integer> sheets = CouncilPlanner.sheetsPerMember(slots, result, items);

        String unit = school ? "cấp Trường" : "cấp Khoa " + pool.stream().findFirst().map(this::departmentName)
                .orElseGet(() -> selected.getFirst().getDepartment() == null ? "" : selected.getFirst().getDepartment().getDepartmentName());
        Map<String, Innovation> byId = pool.stream().collect(Collectors.toMap(Innovation::getId, i -> i));
        List<PlannedCouncil> planned = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            List<PlannedMember> members = new ArrayList<>();
            for (int j = 0; j < slot.members().size(); j++) {
                var p = slot.members().get(j);
                User u = selected.stream().filter(x -> x.getId().equals(p.id())).findFirst().orElseThrow();
                members.add(new PlannedMember(p.id(), u.getFullName(), u.getPersonalId(), p.departmentName(),
                        j == 0 ? CouncilRole.CHU_TICH : j == 1 ? CouncilRole.THU_KY : CouncilRole.UY_VIEN, sheets.getOrDefault(p.id(), 0)));
            }
            List<PlannedInnovation> ideas = result.bySlot().get(slot.key()).stream().map(pl -> new PlannedInnovation(pl.itemId(),
                    byId.get(pl.itemId()).getInnovationName(), departmentName(byId.get(pl.itemId())),
                    pl.authorConflicts(), pl.sameDepartmentMembers(), pl.eligibleReviewers(),
                    List.copyOf(items.get(pl.itemId()).authorIds()))).toList();
            planned.add(new PlannedCouncil(slot.key(), "Hội đồng chấm sáng kiến " + unit.trim() + " – Tiểu ban " + (i + 1), members, ideas));
        }
        List<String> warnings = new ArrayList<>(result.warnings());
        if (alreadySeated > 0) warnings.add(alreadySeated + " giảng viên đã ngồi hội đồng " + (school ? "Trường" : "Khoa")
                + " khác của đợt nên không có trong danh sách.");
        if (items.isEmpty()) warnings.add(school
                ? "Chưa có sáng kiến đạt cấp Khoa. Khi Khoa duyệt, hệ thống tự phân bổ đều vào các hội đồng Trường."
                : "Khoa chưa có sáng kiến chờ chấm trong đợt này.");
        if (size % 2 == 0) warnings.add("Nên dùng số thành viên lẻ để tránh hòa điểm khi tranh luận.");
        List<Candidate> candidateViews = candidates.stream().map(u -> new Candidate(u.getId(), u.getFullName(), u.getPersonalId(),
                u.getDepartment() == null ? null : u.getDepartment().getDepartmentName(), authored.getOrDefault(u.getId(), 0))).toList();
        return new PlanResponse(suggested, count, size, items.size(), candidateViews, planned, fairness(planned), warnings);
    }

    private static Fairness fairness(List<PlannedCouncil> planned) {
        IntSummaryStatistics load = planned.stream().mapToInt(c -> c.innovations().size()).summaryStatistics();
        IntSummaryStatistics sheet = planned.stream().flatMap(c -> c.members().stream()).mapToInt(PlannedMember::sheets).summaryStatistics();
        var all = planned.stream().flatMap(c -> c.innovations().stream()).toList();
        return new Fairness(load.getCount() == 0 ? 0 : load.getMin(), load.getCount() == 0 ? 0 : load.getMax(),
                sheet.getCount() == 0 ? 0 : sheet.getMin(), sheet.getCount() == 0 ? 0 : sheet.getMax(),
                (int) all.stream().filter(i -> i.authorConflicts() > 0).count(),
                (int) all.stream().filter(i -> i.sameDepartmentMembers() > 0).count(),
                (int) all.stream().filter(i -> i.eligibleReviewers() < CouncilPlanner.MIN_REVIEWERS).count());
    }

    private List<User> candidates(boolean school, String departmentId) {
        Stream<User> all = school ? users.findActiveWithRoles().stream() : users.findByDepartment_Id(departmentId).stream();
        return all.filter(u -> !u.isDisabled())
                .filter(u -> u.getRoles() == null || u.getRoles().stream().noneMatch(r -> PredefinedRole.ADMIN_ROLE.equals(r.getName())))
                .sorted(Comparator.comparing((User u) -> u.getDepartment() == null ? "" : Objects.toString(u.getDepartment().getDepartmentName(), ""))
                        .thenComparing(u -> Objects.toString(u.getFullName(), "")))
                .toList();
    }

    // ── Phân bổ vào hội đồng đang hoạt động ─────────────────────────────────

    /**
     * Phân bổ các sáng kiến đang chờ hội đồng (chưa gán) vào các hội đồng đang hoạt động cùng cấp/đợt (/khoa).
     * {@code rebalance}: cũng xếp lại những bài đã gán nhưng chưa có phiếu nào, để tải các hội đồng đều nhau.
     */
    public DistributeResponse distribute(String roundId, ReviewCouncilLevelEnum level, String departmentId, boolean rebalance, String actor) {
        boolean school = level == ReviewCouncilLevelEnum.TRUONG;
        List<Council> active = councils.findByInnovationRound_Id(roundId).stream()
                .filter(c -> c.getReviewCouncilLevelEnum() == level)
                .filter(c -> school || c.getDepartment() != null && c.getDepartment().getId().equals(departmentId))
                .filter(c -> c.getStatus() == CouncilStatus.NEW || c.getStatus() == CouncilStatus.IN_PROGRESS)
                .sorted(Comparator.comparing(Council::getCode, Comparator.nullsLast(String::compareTo)))
                .toList();
        List<Innovation> waiting = waiting(roundId, level, departmentId).stream()
                .filter(i -> !assignments.existsElsewhere(i.getId(), level, roundId, "")).toList();
        if (active.isEmpty()) return new DistributeResponse(0, 0, waiting.isEmpty() ? List.of()
                : List.of("Chưa có hội đồng đang hoạt động để nhận " + waiting.size() + " sáng kiến."));

        Map<String, CouncilInnovation> movable = new HashMap<>();
        List<CouncilPlanner.Slot> slots = new ArrayList<>();
        for (Council council : active) {
            List<String> fixed = new ArrayList<>();
            boolean lockedRoster = school && votes.hasVotes(council.getId());
            for (CouncilInnovation ci : assignments.findByCouncil_Id(council.getId())) {
                boolean untouched = rebalance && !lockedRoster
                        && ci.getInnovation().getStatus() == CouncilScoringRules.pendingStatus(level)
                        && scores.findByCouncilMember_Council_IdAndInnovation_Id(council.getId(), ci.getInnovation().getId()).isEmpty();
                if (untouched) movable.put(ci.getInnovation().getId(), ci); else fixed.add(ci.getInnovation().getId());
            }
            slots.add(new CouncilPlanner.Slot(council.getId(), council.getCouncilMembers().stream()
                    .map(m -> person(m.getUser())).toList(), fixed));
        }
        List<Innovation> pool = new ArrayList<>(waiting);
        movable.values().forEach(ci -> pool.add(ci.getInnovation()));
        CouncilPlanner.Result result = CouncilPlanner.assign(slots, pool.stream().map(CouncilDistributionService::item).toList(), school);

        Map<String, Council> byId = active.stream().collect(Collectors.toMap(Council::getId, c -> c));
        Map<String, Innovation> ideas = pool.stream().collect(Collectors.toMap(Innovation::getId, i -> i, (a, b) -> a));
        int assigned = 0, moved = 0;
        for (var entry : result.bySlot().entrySet()) {
            Council target = byId.get(entry.getKey());
            for (var placement : entry.getValue()) {
                Innovation idea = ideas.get(placement.itemId());
                CouncilInnovation previous = movable.get(idea.getId());
                if (previous != null) {
                    if (previous.getCouncil().getId().equals(target.getId())) continue;
                    previous.getCouncil().getCouncilInnovations().remove(previous);
                    assignments.delete(previous);
                    assignments.flush();
                    moved++;
                } else assigned++;
                CouncilInnovation link = CouncilInnovation.builder().council(target).innovation(idea)
                        .assignedAt(new Date()).assignedBy(actor).build();
                target.getCouncilInnovations().add(assignments.save(link));
                if (idea.isScore() || school) idea.setStatus(CouncilScoringRules.pendingStatus(level));
                innovations.save(idea);
                target.setStatus(CouncilStatus.IN_PROGRESS);
            }
        }
        for (Council council : active)
            if (council.getStatus() == CouncilStatus.IN_PROGRESS && assignments.countByCouncil_Id(council.getId()) == 0)
                council.setStatus(CouncilStatus.NEW);
        councils.saveAll(active);
        return new DistributeResponse(assigned, moved, result.warnings());
    }

    /** Sáng kiến đang chờ hội đồng cấp này: Khoa = đã nộp của khoa; Trường = đã đạt cấp Khoa. */
    private List<Innovation> waiting(String roundId, ReviewCouncilLevelEnum level, String departmentId) {
        return level == ReviewCouncilLevelEnum.TRUONG
                ? innovations.findReadyForSchool(roundId)
                : innovations.findSubmittedForCouncil(roundId, departmentId);
    }

    static CouncilPlanner.Item item(Innovation innovation) {
        Set<String> authors = new HashSet<>(), departments = new HashSet<>();
        Stream.concat(Stream.ofNullable(innovation.getUser()),
                        innovation.getCoInnovation() == null ? Stream.empty() : innovation.getCoInnovation().stream().map(CoInnovation::getUser))
                .filter(Objects::nonNull).forEach(u -> {
                    authors.add(u.getId());
                    if (u.getDepartment() != null) departments.add(u.getDepartment().getId());
                });
        return new CouncilPlanner.Item(innovation.getId(), innovation.getInnovationName(), authors, departments);
    }

    static CouncilPlanner.Person person(User user) {
        return new CouncilPlanner.Person(user.getId(), user.getFullName(),
                user.getDepartment() == null ? null : user.getDepartment().getId(),
                user.getDepartment() == null ? null : user.getDepartment().getDepartmentName());
    }

    private String departmentName(Innovation innovation) {
        return innovation.getUser() == null || innovation.getUser().getDepartment() == null ? null
                : innovation.getUser().getDepartment().getDepartmentName();
    }
}
