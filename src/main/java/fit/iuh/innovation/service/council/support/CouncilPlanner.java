package fit.iuh.innovation.service.council.support;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Thuật toán chia hội đồng chấm sáng kiến — công bằng về số người và khối lượng chấm.
 *
 * <p><b>Chia thành viên</b> ({@link #splitMembers}): sắp giảng viên theo (khoa, số sáng kiến mình
 * là tác giả giảm dần) rồi chia kiểu "rắn" (1→k, k→1, 1→k…) vào k hội đồng. Số người các hội đồng
 * lệch nhau tối đa 1; mỗi hội đồng trộn đều các khoa; những người có sáng kiến bị rải ra các hội
 * đồng khác nhau (để sáng kiến của họ luôn có hội đồng "sạch" để chấm).
 *
 * <p><b>Chia sáng kiến</b> ({@link #assign}): tham lam, sáng kiến khó xếp nhất làm trước. Trần tải
 * {@code ceil(N/k)} mỗi hội đồng (ràng buộc cứng → số bài lệch nhau tối đa 1). Chi phí đặt sáng
 * kiến i vào hội đồng c: {@code 1000·(tác giả/đồng tác giả của i ngồi trong c) + 10·(thành viên c
 * cùng khoa với tác giả — chỉ cấp Trường) + tải(c)}. Sáng kiến phải còn ít nhất {@link
 * #MIN_REVIEWERS} người chấm hợp lệ; không đạt thì vẫn xếp nhưng báo cảnh báo.
 */
public final class CouncilPlanner {
    private CouncilPlanner() {}

    /** Số người chấm tối thiểu cho mỗi sáng kiến; ít hơn thì vẫn xếp nhưng kèm cảnh báo. */
    public static final int MIN_REVIEWERS = 3;

    /**
     * Tối đa người mỗi hội đồng — quá thì khối lượng họp / tổng hợp phiếu không đáng, nên lập thêm
     * hội đồng.
     */
    public static final int MAX_PER_COUNCIL = 7;

    /**
     * Trọng số chi phí: có tác giả trong hội đồng phạt rất nặng; mỗi thành viên cùng khoa phạt nhẹ
     * (chỉ cấp Trường).
     */
    static final int AUTHOR_COST = 1000, SAME_DEPARTMENT_COST = 10;

    /** Giảng viên có thể xếp vào hội đồng. */
    public record Person(String id, String name, String departmentId, String departmentName) {}

    /** Sáng kiến cần xếp: id tác giả/đồng tác giả và khoa của họ (để tránh xung đột). */
    public record Item(
            String id, String name, Set<String> authorIds, Set<String> authorDepartmentIds) {}

    /** Hội đồng (mới hoặc đang có): thành viên và các sáng kiến đã cố định (không di chuyển). */
    public record Slot(String key, List<Person> members, List<String> fixedItemIds) {}

    /**
     * Vị trí đã xếp của một sáng kiến.
     *
     * @param itemId id sáng kiến
     * @param slotKey khóa hội đồng nhận sáng kiến
     * @param authorConflicts số tác giả/đồng tác giả đang ngồi trong hội đồng đó
     * @param sameDepartmentMembers số thành viên cùng khoa với tác giả (chỉ tính ở cấp Trường)
     * @param eligibleReviewers số người chấm hợp lệ
     */
    public record Placement(
            String itemId,
            String slotKey,
            int authorConflicts,
            int sameDepartmentMembers,
            int eligibleReviewers) {}

    /** Kết quả chia: danh sách sáng kiến theo từng hội đồng và các cảnh báo cho người dùng. */
    public record Result(Map<String, List<Placement>> bySlot, List<String> warnings) {}

    /** Mức gợi ý: mỗi hội đồng chấm tối đa chừng này sáng kiến, và có chừng này người. */
    public static final int ITEMS_PER_COUNCIL = 10, PEOPLE_PER_COUNCIL = 5;

    /**
     * Số hội đồng đề xuất theo tổng sáng kiến: {@code ceil(số bài / 10)}, ít nhất 1; nếu đã biết số
     * người ({@code people > 0}) thì không vượt quá số hội đồng lập được với mỗi hội đồng ≥ {@link
     * #MIN_REVIEWERS} người. Chỉ là gợi ý — người dùng sửa được.
     */
    public static int suggestedCount(int items, int people) {
        int count = Math.max(1, (items + ITEMS_PER_COUNCIL - 1) / ITEMS_PER_COUNCIL);
        if (people > 0) count = Math.min(count, Math.max(1, people / MIN_REVIEWERS));
        return count;
    }

    /**
     * Giảng viên chọn sẵn cho {@code councils} hội đồng (mỗi hội đồng {@link #PEOPLE_PER_COUNCIL}
     * người): ưu tiên người không có sáng kiến trong đợt (tránh trùng tác giả), thiếu thì lấy người
     * có ít sáng kiến nhất. Giữ thứ tự danh sách gốc.
     */
    public static List<String> suggestedPeople(
            List<Person> candidates, Map<String, Integer> authored, int councils) {
        int want = Math.max(1, councils) * PEOPLE_PER_COUNCIL;
        List<Person> ranked = new ArrayList<>(candidates);
        ranked.sort(
                Comparator.comparingInt(
                        (Person p) ->
                                authored.getOrDefault(p.id(), 0))); // sort ổn định: giữ thứ tự gốc
        Set<String> picked =
                ranked.stream().limit(want).map(Person::id).collect(Collectors.toSet());
        return candidates.stream().map(Person::id).filter(picked::contains).toList();
    }

    /**
     * Chia giảng viên vào {@code councils} hội đồng theo kiểu "rắn" (xem mô tả lớp).
     *
     * <p>Sắp theo (khoa, số sáng kiến là tác giả giảm dần, tên, id) để kết quả ổn định giữa các lần
     * chạy.
     *
     * @param people giảng viên được chọn
     * @param councils số hội đồng (≥ 1)
     * @param authoredCount số sáng kiến mỗi người là tác giả trong đợt
     * @return danh sách thành viên của từng hội đồng
     * @throws IllegalArgumentException khi {@code councils < 1}
     */
    public static List<List<Person>> splitMembers(
            List<Person> people, int councils, Map<String, Integer> authoredCount) {
        if (councils < 1) throw new IllegalArgumentException("Số hội đồng phải ≥ 1");
        List<Person> sorted = new ArrayList<>(people);
        sorted.sort(
                Comparator.comparing((Person p) -> Objects.toString(p.departmentId(), ""))
                        .thenComparing(p -> -authoredCount.getOrDefault(p.id(), 0))
                        .thenComparing(p -> Objects.toString(p.name(), ""))
                        .thenComparing(Person::id));
        List<List<Person>> out = new ArrayList<>();
        for (int i = 0; i < councils; i++) out.add(new ArrayList<>());
        for (int i = 0; i < sorted.size(); i++) {
            int round = i / councils, pos = i % councils;
            out.get(round % 2 == 0 ? pos : councils - 1 - pos).add(sorted.get(i));
        }
        return out;
    }

    /**
     * Chia sáng kiến vào các hội đồng khi chưa có phân công cũ.
     *
     * @param school {@code true} cho cấp Trường (tính thêm chi phí thành viên cùng khoa)
     * @see #assign(List, List, boolean, Map)
     */
    public static Result assign(List<Slot> slots, List<Item> items, boolean school) {
        return assign(slots, items, school, Map.of());
    }

    /**
     * Như {@link #assign(List, List, boolean)}, nhưng {@code current} (sáng kiến → hội đồng đang
     * giữ) được ưu tiên giữ nguyên khi chi phí ngang nhau — chia lại khi thêm hội đồng chỉ chuyển
     * đúng số bài cần để cân tải, không xáo trộn các bài khác.
     */
    public static Result assign(
            List<Slot> slots, List<Item> items, boolean school, Map<String, String> current) {
        List<String> warnings = new ArrayList<>();
        Map<String, List<Placement>> bySlot = new LinkedHashMap<>();
        slots.forEach(s -> bySlot.put(s.key(), new ArrayList<>()));
        if (slots.isEmpty()) {
            if (!items.isEmpty())
                warnings.add("Chưa có hội đồng nào để phân bổ " + items.size() + " sáng kiến.");
            return new Result(bySlot, warnings);
        }
        int fixed = slots.stream().mapToInt(s -> s.fixedItemIds().size()).sum();
        int cap = (int) Math.ceil((fixed + items.size()) / (double) slots.size());
        Map<String, Integer> load = new HashMap<>();
        slots.forEach(s -> load.put(s.key(), s.fixedItemIds().size()));

        // sáng kiến có ít hội đồng "sạch" (không tác giả, không người cùng khoa) xếp trước
        List<Item> ordered = new ArrayList<>(items);
        ordered.sort(
                Comparator.comparingInt(
                                (Item i) ->
                                        (int)
                                                slots.stream()
                                                        .filter(
                                                                s ->
                                                                        cost(s, i, school, 0)
                                                                                < SAME_DEPARTMENT_COST)
                                                        .count())
                        .thenComparing(Item::id));
        for (Item item : ordered) {
            Slot best = null;
            int bestCost = Integer.MAX_VALUE;
            for (Slot slot : slots) {
                int l = load.get(slot.key());
                if (l >= cap) continue;
                // ×2 + 1 nếu phải chuyển: hoà chi phí thì ở lại hội đồng cũ
                int c =
                        2 * cost(slot, item, school, l)
                                + (current.containsKey(item.id())
                                                && !slot.key().equals(current.get(item.id()))
                                        ? 1
                                        : 0);
                if (c < bestCost) {
                    best = slot;
                    bestCost = c;
                }
            }
            if (best == null) {
                // mọi hội đồng đã đầy (chỉ xảy ra khi tải cố định lệch sẵn): chọn hội đồng nhẹ nhất
                best =
                        slots.stream()
                                .min(
                                        Comparator.comparingInt((Slot s) -> load.get(s.key()))
                                                .thenComparing(Slot::key))
                                .orElseThrow();
            }
            int authors = authorConflicts(best, item),
                    sameDept = school ? sameDepartment(best, item) : 0;
            // tác giả ngồi trong hội đồng vẫn chấm (chỉ cảnh báo) — số người chấm = số thành viên
            int eligible = best.members().size();
            bySlot.get(best.key())
                    .add(new Placement(item.id(), best.key(), authors, sameDept, eligible));
            load.merge(best.key(), 1, Integer::sum);
            if (eligible < MIN_REVIEWERS)
                warnings.add(
                        "“"
                                + item.name()
                                + "” chỉ có "
                                + eligible
                                + " người chấm (cần ≥ "
                                + MIN_REVIEWERS
                                + ").");
            else if (authors > 0)
                warnings.add(
                        "“"
                                + item.name()
                                + "” nằm trong hội đồng có tác giả — tác giả vẫn được chấm bài của mình (cảnh báo xung đột lợi ích).");
            else if (sameDept > 0)
                warnings.add(
                        "“"
                                + item.name()
                                + "” có "
                                + sameDept
                                + " thành viên cùng khoa với tác giả (không còn hội đồng phù hợp hơn).");
        }
        return new Result(bySlot, warnings);
    }

    /**
     * Chi phí đặt sáng kiến vào hội đồng: phạt tác giả + phạt cùng khoa (cấp Trường) + tải hiện
     * tại.
     */
    static int cost(Slot slot, Item item, boolean school, int load) {
        return AUTHOR_COST * authorConflicts(slot, item)
                + (school ? SAME_DEPARTMENT_COST * sameDepartment(slot, item) : 0)
                + load;
    }

    /** Số tác giả/đồng tác giả của sáng kiến đang là thành viên hội đồng. */
    public static int authorConflicts(Slot slot, Item item) {
        return (int) slot.members().stream().filter(m -> item.authorIds().contains(m.id())).count();
    }

    /** Số thành viên (không phải tác giả) cùng khoa với một trong các tác giả. */
    public static int sameDepartment(Slot slot, Item item) {
        return (int)
                slot.members().stream()
                        .filter(
                                m ->
                                        !item.authorIds().contains(m.id())
                                                && m.departmentId() != null
                                                && item.authorDepartmentIds()
                                                        .contains(m.departmentId()))
                        .count();
    }

    /** Số phiếu mỗi người phải chấm (bỏ các bài mình là tác giả) — để so khối lượng. */
    public static Map<String, Integer> sheetsPerMember(
            List<Slot> slots, Result result, Map<String, Item> items) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Slot slot : slots) {
            List<String> ids = new ArrayList<>(slot.fixedItemIds());
            result.bySlot().getOrDefault(slot.key(), List.of()).forEach(p -> ids.add(p.itemId()));
            for (Person m : slot.members()) {
                int n =
                        (int)
                                ids.stream()
                                        .filter(
                                                id ->
                                                        items.get(id) == null
                                                                || !items.get(id)
                                                                        .authorIds()
                                                                        .contains(m.id()))
                                        .count();
                out.merge(m.id(), n, Integer::sum);
            }
        }
        return out;
    }

    /** Đếm số sáng kiến mỗi người là tác giả/đồng tác giả (id người dùng → số bài). */
    public static Map<String, Integer> authoredCount(Collection<Item> items) {
        return items.stream()
                .flatMap(i -> i.authorIds().stream())
                .collect(Collectors.toMap(id -> id, id -> 1, Integer::sum));
    }
}
