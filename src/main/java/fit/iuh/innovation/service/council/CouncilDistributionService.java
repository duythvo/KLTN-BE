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
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Nối {@link CouncilPlanner} với dữ liệu: đề xuất phương án, phân bổ sáng kiến vào các hội đồng
 * đang hoạt động.
 */
@Service
@RequiredArgsConstructor
public class CouncilDistributionService {
    private final CouncilRepository councils;
    private final CouncilInnovationRepository assignments;
    private final InnovationRepository innovations;
    private final ReviewScoreRepository scores;
    private final SchoolVoteRepository votes;
    private final UserRepository users;
    private final fit.iuh.innovation.repository.council.CouncilMemberRepository memberships;
    private final fit.iuh.notification.NotificationService notifications;

    // ── Đề xuất ─────────────────────────────────────────────────────────────

    /**
     * Đề xuất phương án chia hội đồng (chỉ tính toán, không ghi dữ liệu).
     *
     * <p>Hai bước trên giao diện:
     *
     * <ol>
     *   <li>Chưa chọn giảng viên ({@code userIds} rỗng): trả danh sách ứng viên chưa ngồi hội đồng
     *       cùng cấp trong đợt, số hội đồng gợi ý và những người được chọn sẵn.
     *   <li>Đã chọn giảng viên: chia người vào {@code councilCount} hội đồng (kiểu "rắn"), chia
     *       sáng kiến (bài chưa có hội đồng + bài chưa ai chấm ở hội đồng đang hoạt động) cho đều,
     *       đề xuất Chủ tịch / Thư ký, kèm chỉ số công bằng và cảnh báo.
     * </ol>
     *
     * @throws AppException {@code DEPARTMENT_NOT_EXISTED} khi lập cấp Khoa mà thiếu khoa; {@code
     *     INVALID_REQUEST} khi chọn dưới 3 người hoặc số hội đồng không đủ 3 người mỗi hội đồng
     */
    public PlanResponse plan(PlanRequest request) {
        boolean school = request.level() == ReviewCouncilLevelEnum.TRUONG;
        if (!school && (request.departmentId() == null || request.departmentId().isBlank()))
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        // bài chưa có hội đồng (bài "Chỉ theo dõi" đã gán vẫn ở trạng thái Đã nộp
        // → phải lọc, không thì lưu phương án bị lỗi)
        List<Innovation> unassigned =
                waiting(request.roundId(), request.level(), request.departmentId()).stream()
                        .filter(
                                i ->
                                        !assignments.existsElsewhere(
                                                i.getId(), request.level(), request.roundId(), ""))
                        .toList();
        // hội đồng cũ đang hoạt động: bài chưa ai chấm được chia lại cho đều với hội đồng sắp lập
        Active existing = active(request.roundId(), request.level(), request.departmentId(), true);
        List<Innovation> pool = new ArrayList<>(unassigned);
        existing.movable().values().forEach(ci -> pool.add(ci.getInnovation()));
        int fixedLoad = existing.slots().stream().mapToInt(sl -> sl.fixedItemIds().size()).sum();
        int total = pool.size() + fixedLoad;
        Map<String, CouncilPlanner.Item> items = new LinkedHashMap<>();
        pool.forEach(i -> items.put(i.getId(), item(i)));
        Map<String, Integer> authored = CouncilPlanner.authoredCount(items.values());

        // chỉ người chưa ngồi hội đồng nào của cấp này trong đợt (mỗi người một hội đồng mỗi cấp)
        Map<String, String> seatedIn = new HashMap<>();
        memberships
                .seatedCouncilNames(request.roundId(), request.level())
                .forEach(row -> seatedIn.putIfAbsent((String) row[0], (String) row[1]));
        Set<String> seated = seatedIn.keySet();
        List<User> all = candidates(school, request.departmentId());
        List<Seated> seatedViews =
                all.stream()
                        .filter(u -> seated.contains(u.getId()))
                        .map(
                                u ->
                                        new Seated(
                                                u.getId(),
                                                u.getFullName(),
                                                u.getDepartment() == null
                                                        ? null
                                                        : u.getDepartment().getDepartmentName(),
                                                seatedIn.get(u.getId())))
                        .toList();
        // gợi ý không vượt số bài đang chờ; người dùng vẫn lập nhiều hơn được
        // (cấp Trường: bài đến sau khi hội đồng Khoa đóng)
        int maxCouncils = Math.max(1, pool.size());
        List<User> candidates = all.stream().filter(u -> !seated.contains(u.getId())).toList();
        int alreadySeated = all.size() - candidates.size();
        String levelName = school ? "Trường" : "Khoa";
        List<Candidate> candidateViews =
                candidates.stream()
                        .map(
                                u ->
                                        new Candidate(
                                                u.getId(),
                                                u.getFullName(),
                                                u.getPersonalId(),
                                                u.getDepartment() == null
                                                        ? null
                                                        : u.getDepartment().getDepartmentName(),
                                                authored.getOrDefault(u.getId(), 0)))
                        .toList();
        List<String> notes = new ArrayList<>();
        if (!existing.councils().isEmpty())
            notes.add(
                    "Đã có "
                            + existing.councils().size()
                            + " hội đồng "
                            + (school ? "Trường" : "Khoa")
                            + " đang giữ "
                            + (fixedLoad + existing.movable().size())
                            + " bài; bài chưa ai chấm sẽ được chia lại cho đều với hội đồng mới.");
        if (alreadySeated > 0)
            notes.add(
                    alreadySeated
                            + " giảng viên đã ngồi hội đồng "
                            + levelName
                            + " khác (hiện mờ, không chọn được).");
        // chưa chọn ai: trả danh sách ứng viên + đề xuất theo tổng sáng kiến
        // (số hội đồng, người chọn sẵn) — người dùng sửa tuỳ ý
        if (request.userIds() == null || request.userIds().isEmpty()) {
            if (candidates.size() < CouncilPlanner.MIN_REVIEWERS)
                notes.add("Cần ít nhất 3 giảng viên chưa ngồi hội đồng.");
            int suggested =
                    Math.min(
                            maxCouncils,
                            newCouncils(total, existing.councils().size(), candidates.size()));
            List<String> picks =
                    CouncilPlanner.suggestedPeople(
                            candidates.stream().map(CouncilDistributionService::person).toList(),
                            authored,
                            suggested);
            if (total > 0)
                notes.add(
                        "Đề xuất "
                                + suggested
                                + " hội đồng"
                                + (existing.councils().isEmpty() ? "" : " mới")
                                + " cho "
                                + total
                                + " sáng kiến (tối đa "
                                + CouncilPlanner.ITEMS_PER_COUNCIL
                                + " bài / hội đồng).");
            return new PlanResponse(
                    suggested,
                    0,
                    items.size(),
                    candidateViews,
                    picks,
                    List.of(),
                    fairness(List.of()),
                    notes,
                    seatedViews,
                    maxCouncils,
                    CouncilPlanner.MIN_REVIEWERS,
                    CouncilPlanner.MAX_PER_COUNCIL);
        }
        Set<String> chosen = new HashSet<>(request.userIds());
        List<User> selected = candidates.stream().filter(u -> chosen.contains(u.getId())).toList();
        if (selected.size() < CouncilPlanner.MIN_REVIEWERS)
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Cần chọn ít nhất 3 giảng viên chưa ngồi hội đồng.");

        int suggested =
                Math.min(
                        maxCouncils,
                        newCouncils(total, existing.councils().size(), selected.size()));
        int count = request.councilCount() == null ? suggested : request.councilCount();
        if (count < 1 || count * CouncilPlanner.MIN_REVIEWERS > selected.size())
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Với "
                            + selected.size()
                            + " giảng viên chỉ lập được tối đa "
                            + selected.size() / CouncilPlanner.MIN_REVIEWERS
                            + " hội đồng (mỗi hội đồng ≥ 3 người).");

        // dùng HẾT người đã chọn; chia kiểu rắn
        // → số người các hội đồng lệch nhau tối đa 1, trộn khoa, rải người có sáng kiến
        List<CouncilPlanner.Person> people =
                selected.stream().map(CouncilDistributionService::person).toList();
        List<List<CouncilPlanner.Person>> groups =
                CouncilPlanner.splitMembers(people, count, authored);
        List<CouncilPlanner.Slot> slots = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++)
            slots.add(new CouncilPlanner.Slot("HD" + (i + 1), groups.get(i), List.of()));
        List<CouncilPlanner.Slot> allSlots = new ArrayList<>(existing.slots());
        allSlots.addAll(slots);
        CouncilPlanner.Result result =
                CouncilPlanner.assign(
                        allSlots, new ArrayList<>(items.values()), school, existing.current());
        Map<String, Integer> sheets = CouncilPlanner.sheetsPerMember(slots, result, items);

        String deptName =
                school
                        ? ""
                        : Objects.toString(
                                        pool.stream()
                                                .findFirst()
                                                .map(this::departmentName)
                                                .orElseGet(
                                                        () ->
                                                                selected.getFirst().getDepartment()
                                                                                == null
                                                                        ? ""
                                                                        : selected.getFirst()
                                                                                .getDepartment()
                                                                                .getDepartmentName()),
                                        "")
                                .trim();
        // tên khoa thường đã bắt đầu bằng "Khoa" → tránh "cấp Khoa Khoa …"
        String unit =
                school
                        ? "cấp Trường"
                        : deptName.toLowerCase(java.util.Locale.ROOT).startsWith("khoa")
                                ? "cấp " + deptName
                                : "cấp Khoa " + deptName;
        Map<String, Innovation> byId =
                pool.stream().collect(Collectors.toMap(Innovation::getId, i -> i));
        List<PlannedCouncil> planned = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            List<PlannedMember> members = new ArrayList<>();
            // Chủ tịch / Thư ký đề xuất:
            // người không có bài trong hội đồng, học hàm – học vị cao trước
            Set<String> slotAuthors =
                    result.bySlot().get(slot.key()).stream()
                            .flatMap(pl -> items.get(pl.itemId()).authorIds().stream())
                            .collect(Collectors.toSet());
            List<CouncilPlanner.Person> ordered = new ArrayList<>(slot.members());
            Map<String, String> names =
                    selected.stream()
                            .collect(
                                    Collectors.toMap(
                                            User::getId,
                                            u -> Objects.toString(u.getFullName(), ""),
                                            (a, b) -> a));
            ordered.sort(
                    Comparator.comparingInt(
                                    (CouncilPlanner.Person p) ->
                                            slotAuthors.contains(p.id()) ? 1 : 0)
                            .thenComparingInt(p -> -titleRank(names.get(p.id()))));
            for (int j = 0; j < ordered.size(); j++) {
                var p = ordered.get(j);
                User u =
                        selected.stream()
                                .filter(x -> x.getId().equals(p.id()))
                                .findFirst()
                                .orElseThrow();
                members.add(
                        new PlannedMember(
                                p.id(),
                                u.getFullName(),
                                u.getPersonalId(),
                                p.departmentName(),
                                j == 0
                                        ? CouncilRole.CHU_TICH
                                        : j == 1 ? CouncilRole.THU_KY : CouncilRole.UY_VIEN,
                                sheets.getOrDefault(p.id(), 0)));
            }
            List<PlannedInnovation> ideas =
                    result.bySlot().get(slot.key()).stream()
                            .map(
                                    pl ->
                                            new PlannedInnovation(
                                                    pl.itemId(),
                                                    byId.get(pl.itemId()).getInnovationName(),
                                                    departmentName(byId.get(pl.itemId())),
                                                    pl.authorConflicts(),
                                                    pl.sameDepartmentMembers(),
                                                    pl.eligibleReviewers(),
                                                    List.copyOf(
                                                            items.get(pl.itemId()).authorIds())))
                            .toList();
            planned.add(
                    new PlannedCouncil(
                            slot.key(),
                            "Hội đồng chấm sáng kiến "
                                    + unit.trim()
                                    + (slots.size() > 1 ? " – Hội đồng " + (i + 1) : ""),
                            members,
                            ideas));
        }
        List<String> warnings = new ArrayList<>(notes);
        for (Council old : existing.councils()) {
            long out =
                    existing.current().entrySet().stream()
                            .filter(e -> e.getValue().equals(old.getId()))
                            .filter(
                                    e ->
                                            result.bySlot().get(old.getId()).stream()
                                                    .noneMatch(
                                                            pl -> pl.itemId().equals(e.getKey())))
                            .count();
            if (out > 0)
                warnings.add(
                        "“"
                                + old.getName()
                                + "” chuyển "
                                + out
                                + " bài chưa ai chấm sang hội đồng mới.");
        }
        if (count > pool.size())
            warnings.add(
                    0,
                    pool.isEmpty()
                            ? "Chưa có bài chờ chấm — các hội đồng sẽ nhận bài khi có (tự chia đều)."
                            : count
                                    + " hội đồng nhưng chỉ có "
                                    + pool.size()
                                    + " bài — "
                                    + (count - pool.size())
                                    + " hội đồng tạm trống, nhận bài khi có thêm.");
        int perCouncil =
                (total + count + existing.councils().size() - 1)
                        / (count + existing.councils().size());
        if (perCouncil > CouncilPlanner.ITEMS_PER_COUNCIL)
            warnings.add(
                    "Mỗi hội đồng chấm khoảng "
                            + perCouncil
                            + " bài, nhiều hơn mức gợi ý "
                            + CouncilPlanner.ITEMS_PER_COUNCIL
                            + ".");
        warnings.addAll(result.warnings());
        if (total == 0)
            warnings.add(
                    school
                            ? "Chưa có sáng kiến đạt cấp Khoa. Khi Khoa duyệt, hệ thống tự phân bổ đều vào các hội đồng Trường."
                            : "Khoa chưa có sáng kiến chờ chấm trong đợt này.");
        if (selected.size() > count * CouncilPlanner.MAX_PER_COUNCIL)
            warnings.add(
                    0,
                    selected.size()
                            + " người cho "
                            + count
                            + " hội đồng — quá "
                            + CouncilPlanner.MAX_PER_COUNCIL
                            + " người / hội đồng, nên lập thêm hội đồng hoặc bớt người.");
        return new PlanResponse(
                suggested,
                count,
                items.size(),
                candidateViews,
                List.of(),
                planned,
                fairness(planned),
                warnings,
                seatedViews,
                maxCouncils,
                CouncilPlanner.MIN_REVIEWERS,
                CouncilPlanner.MAX_PER_COUNCIL);
    }

    /**
     * Chỉ số công bằng của phương án: số bài ít/nhiều nhất mỗi hội đồng, số phiếu ít/nhiều nhất mỗi
     * người, số bài có tác giả trong hội đồng / có thành viên cùng khoa / thiếu người chấm.
     */
    private static Fairness fairness(List<PlannedCouncil> planned) {
        IntSummaryStatistics load =
                planned.stream().mapToInt(c -> c.innovations().size()).summaryStatistics();
        IntSummaryStatistics sheet =
                planned.stream()
                        .flatMap(c -> c.members().stream())
                        .mapToInt(PlannedMember::sheets)
                        .summaryStatistics();
        var all = planned.stream().flatMap(c -> c.innovations().stream()).toList();
        return new Fairness(
                load.getCount() == 0 ? 0 : load.getMin(),
                load.getCount() == 0 ? 0 : load.getMax(),
                sheet.getCount() == 0 ? 0 : sheet.getMin(),
                sheet.getCount() == 0 ? 0 : sheet.getMax(),
                (int) all.stream().filter(i -> i.authorConflicts() > 0).count(),
                (int) all.stream().filter(i -> i.sameDepartmentMembers() > 0).count(),
                (int)
                        all.stream()
                                .filter(i -> i.eligibleReviewers() < CouncilPlanner.MIN_REVIEWERS)
                                .count());
    }

    /**
     * Giảng viên có thể ngồi hội đồng: cấp Trường lấy toàn trường, cấp Khoa lấy trong khoa; sắp
     * theo tên khoa rồi họ tên.
     */
    private List<User> candidates(boolean school, String departmentId) {
        Stream<User> all =
                school
                        ? users.findActiveWithRoles().stream()
                        : users.findByDepartment_Id(departmentId).stream();
        // mọi giảng viên đang hoạt động, kể cả người đang lập hội đồng (CouncilEligibility)
        String creator =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                                        .getAuthentication()
                                == null
                        ? null
                        : org.springframework.security.core.context.SecurityContextHolder
                                .getContext()
                                .getAuthentication()
                                .getName();
        return all.filter(u -> CouncilEligibility.canSit(u, creator))
                .sorted(
                        Comparator.comparing(
                                        (User u) ->
                                                u.getDepartment() == null
                                                        ? ""
                                                        : Objects.toString(
                                                                u.getDepartment()
                                                                        .getDepartmentName(),
                                                                ""))
                                .thenComparing(u -> Objects.toString(u.getFullName(), "")))
                .toList();
    }

    // ── Phân bổ vào hội đồng đang hoạt động ─────────────────────────────────

    /**
     * Phân bổ các sáng kiến đang chờ hội đồng (chưa gán) vào các hội đồng đang hoạt động cùng
     * cấp/đợt (/khoa). {@code rebalance}: cũng xếp lại những bài đã gán nhưng chưa có phiếu nào, để
     * tải các hội đồng đều nhau.
     */
    public DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor) {
        return distribute(roundId, level, departmentId, rebalance, actor, false);
    }

    /**
     * {@code notifyNew}: báo thành viên hội đồng khi nhận thêm bài mới (bài nộp trễ đưa vào hội
     * đồng đang chấm).
     */
    public DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor,
            boolean notifyNew) {
        return distribute(
                roundId, level, departmentId, rebalance, actor, notifyNew, java.util.Set.of());
    }

    /** {@code held}: bài chờ không được tự chia lần này (người dùng đã gỡ khỏi phương án). */
    public DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor,
            boolean notifyNew,
            java.util.Set<String> held) {
        boolean school = level == ReviewCouncilLevelEnum.TRUONG;
        List<Innovation> waiting =
                waiting(roundId, level, departmentId).stream()
                        .filter(i -> !held.contains(i.getId()))
                        .filter(i -> !assignments.existsElsewhere(i.getId(), level, roundId, ""))
                        .toList();
        Active state = active(roundId, level, departmentId, rebalance);
        List<Council> active = state.councils();
        if (active.isEmpty())
            return new DistributeResponse(
                    0,
                    0,
                    waiting.isEmpty()
                            ? List.of()
                            : List.of(
                                    "Chưa có hội đồng đang hoạt động để nhận "
                                            + waiting.size()
                                            + " sáng kiến."));
        Map<String, CouncilInnovation> movable = state.movable();
        List<CouncilPlanner.Slot> slots = state.slots();
        List<Innovation> pool = new ArrayList<>(waiting);
        movable.values().forEach(ci -> pool.add(ci.getInnovation()));
        CouncilPlanner.Result result =
                CouncilPlanner.assign(
                        slots,
                        pool.stream().map(CouncilDistributionService::item).toList(),
                        school,
                        state.current());

        Map<String, Council> byId =
                active.stream().collect(Collectors.toMap(Council::getId, c -> c));
        Map<String, Innovation> ideas =
                pool.stream().collect(Collectors.toMap(Innovation::getId, i -> i, (a, b) -> a));
        int assigned = 0, moved = 0;
        Map<Council, Integer> lost = new HashMap<>(), gained = new HashMap<>();
        for (var entry : result.bySlot().entrySet()) {
            Council target = byId.get(entry.getKey());
            for (var placement : entry.getValue()) {
                Innovation idea = ideas.get(placement.itemId());
                CouncilInnovation previous = movable.get(idea.getId());
                if (previous != null) {
                    if (previous.getCouncil().getId().equals(target.getId())) continue;
                    lost.merge(previous.getCouncil(), 1, Integer::sum);
                    gained.merge(target, 1, Integer::sum);
                    previous.getCouncil().getCouncilInnovations().remove(previous);
                    assignments.delete(previous);
                    assignments.flush();
                    moved++;
                } else {
                    assigned++;
                    if (notifyNew) gained.merge(target, 1, Integer::sum);
                }
                CouncilInnovation link =
                        CouncilInnovation.builder()
                                .council(target)
                                .innovation(idea)
                                .assignedAt(new Date())
                                .assignedBy(actor)
                                .build();
                target.getCouncilInnovations().add(assignments.save(link));
                if (idea.isScore() || school)
                    idea.setStatus(CouncilScoringRules.pendingStatus(level));
                innovations.save(idea);
                target.setStatus(CouncilStatus.IN_PROGRESS);
            }
        }
        for (Council council : active)
            if (council.getStatus() == CouncilStatus.IN_PROGRESS
                    && assignments.countByCouncil_Id(council.getId()) == 0)
                council.setStatus(CouncilStatus.NEW);
        councils.saveAll(active);
        notifyMoves(lost, gained);
        return new DistributeResponse(assigned, moved, result.warnings());
    }

    /**
     * Hội đồng đang hoạt động cùng cấp / đợt (/ khoa); bài chuyển được (chưa ai chấm) và hội đồng
     * đang giữ chúng.
     */
    record Active(
            List<Council> councils,
            Map<String, CouncilInnovation> movable,
            List<CouncilPlanner.Slot> slots,
            Map<String, String> current) {}

    /**
     * Thu thập các hội đồng đang hoạt động (Mới / Đang chấm) cùng cấp, đợt (và khoa nếu cấp Khoa).
     *
     * <p>Với {@code rebalance}, bài đang chờ chấm mà chưa có phiếu nào được coi là chuyển được (trừ
     * hội đồng Trường đã khóa danh sách vì có phiếu biểu quyết); các bài còn lại là tải cố định của
     * hội đồng.
     */
    Active active(
            String roundId, ReviewCouncilLevelEnum level, String departmentId, boolean rebalance) {
        boolean school = level == ReviewCouncilLevelEnum.TRUONG;
        List<Council> list =
                councils.findByInnovationRound_Id(roundId).stream()
                        .filter(c -> c.getReviewCouncilLevelEnum() == level)
                        .filter(
                                c ->
                                        school
                                                || c.getDepartment() != null
                                                        && c.getDepartment()
                                                                .getId()
                                                                .equals(departmentId))
                        .filter(
                                c ->
                                        c.getStatus() == CouncilStatus.NEW
                                                || c.getStatus() == CouncilStatus.IN_PROGRESS)
                        .sorted(
                                Comparator.comparing(
                                        Council::getCode, Comparator.nullsLast(String::compareTo)))
                        .toList();
        Map<String, CouncilInnovation> movable = new HashMap<>();
        Map<String, String> current = new HashMap<>();
        List<CouncilPlanner.Slot> slots = new ArrayList<>();
        for (Council council : list) {
            List<String> fixed = new ArrayList<>();
            boolean lockedRoster = school && votes.hasVotes(council.getId());
            for (CouncilInnovation ci : assignments.findByCouncil_Id(council.getId())) {
                boolean untouched =
                        rebalance
                                && !lockedRoster
                                && ci.getInnovation().getStatus()
                                        == CouncilScoringRules.pendingStatus(level)
                                && scores.findByCouncilMember_Council_IdAndInnovation_Id(
                                                council.getId(), ci.getInnovation().getId())
                                        .isEmpty();
                if (untouched) {
                    movable.put(ci.getInnovation().getId(), ci);
                    current.put(ci.getInnovation().getId(), council.getId());
                } else fixed.add(ci.getInnovation().getId());
            }
            slots.add(
                    new CouncilPlanner.Slot(
                            council.getId(),
                            council.getCouncilMembers().stream()
                                    .map(m -> person(m.getUser()))
                                    .toList(),
                            fixed));
        }
        return new Active(list, movable, slots, current);
    }

    /**
     * Số hội đồng nên lập thêm: đủ để mỗi hội đồng (cũ + mới) chấm ≤ 10 bài, ít nhất 1, không vượt
     * số người cho phép.
     */
    static int newCouncils(int totalItems, int existing, int people) {
        int need =
                Math.max(
                        1,
                        (totalItems + CouncilPlanner.ITEMS_PER_COUNCIL - 1)
                                        / CouncilPlanner.ITEMS_PER_COUNCIL
                                - existing);
        return people > 0
                ? Math.min(need, Math.max(1, people / CouncilPlanner.MIN_REVIEWERS))
                : need;
    }

    /**
     * Chuyển các bài đang ở hội đồng cũ (chưa ai chấm) sang hội đồng chỉ định — dùng khi lưu phương
     * án có hội đồng mới. Bài đã có phiếu hoặc không thuộc hội đồng đang hoạt động thì bỏ qua. Trả
     * số bài đã chuyển.
     */
    public int move(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            Map<String, Council> targets,
            String actor) {
        Map<String, CouncilInnovation> movable =
                active(roundId, level, departmentId, true).movable();
        int moved = 0;
        Map<Council, Integer> lost = new HashMap<>(), gained = new HashMap<>();
        for (var entry : targets.entrySet()) {
            CouncilInnovation previous = movable.get(entry.getKey());
            Council target = entry.getValue();
            if (previous == null || previous.getCouncil().getId().equals(target.getId())) continue;
            Council from = previous.getCouncil();
            lost.merge(from, 1, Integer::sum);
            gained.merge(target, 1, Integer::sum);
            from.getCouncilInnovations().remove(previous);
            assignments.delete(previous);
            assignments.flush();
            target.getCouncilInnovations()
                    .add(
                            assignments.save(
                                    CouncilInnovation.builder()
                                            .council(target)
                                            .innovation(previous.getInnovation())
                                            .assignedAt(new Date())
                                            .assignedBy(actor)
                                            .build()));
            target.setStatus(CouncilStatus.IN_PROGRESS);
            if (assignments.countByCouncil_Id(from.getId()) == 0) from.setStatus(CouncilStatus.NEW);
            councils.save(from);
            councils.save(target);
            moved++;
        }
        notifyMoves(lost, gained);
        return moved;
    }

    /**
     * Một thông báo gộp cho mỗi thành viên: hội đồng mình mất bao nhiêu bài / nhận thêm bao nhiêu
     * bài.
     */
    private void notifyMoves(Map<Council, Integer> lost, Map<Council, Integer> gained) {
        List<fit.iuh.notification.NotificationService.Message> messages = new ArrayList<>();
        String stamp = String.valueOf(System.currentTimeMillis());
        lost.forEach(
                (council, n) ->
                        council.getCouncilMembers().stream()
                                .filter(m -> m.getUser() != null)
                                .forEach(
                                        m ->
                                                messages.add(
                                                        new fit.iuh.notification.NotificationService
                                                                .Message(
                                                                m.getUser().getId(),
                                                                "Hội đồng được chia lại sáng kiến",
                                                                n
                                                                        + " sáng kiến chưa ai chấm của “"
                                                                        + council.getName()
                                                                        + "” đã chuyển sang hội đồng khác — bạn không cần chấm các bài này.",
                                                                fit.iuh.notification.Notification
                                                                        .Type.INNOVATION_REASSIGNED,
                                                                "/councils/" + council.getId(),
                                                                "reassign-out:"
                                                                        + council.getId()
                                                                        + ":"
                                                                        + stamp
                                                                        + ":"
                                                                        + m.getUser().getId()))));
        gained.forEach(
                (council, n) ->
                        council.getCouncilMembers().stream()
                                .filter(m -> m.getUser() != null)
                                .forEach(
                                        m ->
                                                messages.add(
                                                        new fit.iuh.notification.NotificationService
                                                                .Message(
                                                                m.getUser().getId(),
                                                                "Hội đồng nhận thêm sáng kiến",
                                                                "“"
                                                                        + council.getName()
                                                                        + "” nhận thêm "
                                                                        + n
                                                                        + " sáng kiến cần chấm.",
                                                                fit.iuh.notification.Notification
                                                                        .Type.INNOVATION_REASSIGNED,
                                                                "/councils/" + council.getId(),
                                                                "reassign-in:"
                                                                        + council.getId()
                                                                        + ":"
                                                                        + stamp
                                                                        + ":"
                                                                        + m.getUser().getId()))));
        if (!messages.isEmpty()) notifications.send(messages);
    }

    /**
     * Sáng kiến chưa thuộc hội đồng nào cùng cấp trong đợt — để chọn tay vào {@code council}; kèm
     * cảnh báo tác giả ngồi trong hội đồng.
     */
    public record Assignable(
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            boolean isScore,
            int authorMembers,
            int sameDepartmentMembers) {}

    /**
     * Danh sách cho hộp thoại "Thêm sáng kiến" của {@code council}, kèm số tác giả và (cấp Trường)
     * số thành viên cùng khoa đang ngồi trong hội đồng.
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<Assignable> assignable(Council council) {
        if (council.getInnovationRound() == null) return List.of();
        String roundId = council.getInnovationRound().getId();
        ReviewCouncilLevelEnum level = council.getReviewCouncilLevelEnum();
        String dept = council.getDepartment() == null ? null : council.getDepartment().getId();
        var slot =
                new CouncilPlanner.Slot(
                        council.getId(),
                        council.getCouncilMembers().stream().map(m -> person(m.getUser())).toList(),
                        List.of());
        return waiting(roundId, level, dept).stream()
                .filter(i -> !assignments.existsElsewhere(i.getId(), level, roundId, ""))
                .map(
                        i -> {
                            var it = item(i);
                            return new Assignable(
                                    i.getId(),
                                    i.getInnovationName(),
                                    i.getUser() == null ? null : i.getUser().getFullName(),
                                    i.getUser() == null || i.getUser().getDepartment() == null
                                            ? null
                                            : i.getUser().getDepartment().getDepartmentName(),
                                    i.isScore(),
                                    CouncilPlanner.authorConflicts(slot, it),
                                    level == ReviewCouncilLevelEnum.TRUONG
                                            ? CouncilPlanner.sameDepartment(slot, it)
                                            : 0);
                        })
                .toList();
    }

    /** Sáng kiến đang chờ hội đồng cấp này: Khoa = đã nộp của khoa; Trường = đã đạt cấp Khoa. */
    private List<Innovation> waiting(
            String roundId, ReviewCouncilLevelEnum level, String departmentId) {
        return level == ReviewCouncilLevelEnum.TRUONG
                ? innovations.findReadyForSchool(roundId)
                : innovations.findSubmittedForCouncil(roundId, departmentId);
    }

    /** Chuyển sáng kiến sang dữ liệu cho bộ chia: id tác giả + đồng tác giả và khoa của họ. */
    static CouncilPlanner.Item item(Innovation innovation) {
        Set<String> authors = new HashSet<>(), departments = new HashSet<>();
        Stream.concat(
                        Stream.ofNullable(innovation.getUser()),
                        innovation.getCoInnovation() == null
                                ? Stream.empty()
                                : innovation.getCoInnovation().stream().map(CoInnovation::getUser))
                .filter(Objects::nonNull)
                .forEach(
                        u -> {
                            authors.add(u.getId());
                            if (u.getDepartment() != null)
                                departments.add(u.getDepartment().getId());
                        });
        return new CouncilPlanner.Item(
                innovation.getId(), innovation.getInnovationName(), authors, departments);
    }

    /** Học hàm – học vị ghi ở đầu họ tên (GS. > PGS. > TS. > ThS.); không ghi = 0. */
    static int titleRank(String fullName) {
        String n = fullName == null ? "" : fullName.strip();
        if (n.startsWith("GS.")) return 4;
        if (n.startsWith("PGS.")) return 3;
        if (n.startsWith("TS.")) return 2;
        if (n.startsWith("ThS.")) return 1;
        return 0;
    }

    /** Chuyển người dùng sang dữ liệu cho bộ chia. */
    static CouncilPlanner.Person person(User user) {
        return new CouncilPlanner.Person(
                user.getId(),
                user.getFullName(),
                user.getDepartment() == null ? null : user.getDepartment().getId(),
                user.getDepartment() == null ? null : user.getDepartment().getDepartmentName());
    }

    /** Tên khoa của tác giả chính (null nếu chưa có). */
    private String departmentName(Innovation innovation) {
        return innovation.getUser() == null || innovation.getUser().getDepartment() == null
                ? null
                : innovation.getUser().getDepartment().getDepartmentName();
    }
}
