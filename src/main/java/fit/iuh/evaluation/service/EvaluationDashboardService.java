package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Trang Tổng quan đánh giá & thi đua: số liệu một đợt. Toàn trường / Hội đồng trường xem mọi đơn vị (lọc được theo đơn vị);
 * lãnh đạo / thư ký / QTV khoa chỉ đơn vị mình; người khác không có số liệu tổng hợp.
 */
@Service
@RequiredArgsConstructor
public class EvaluationDashboardService {

    private final EvaluationAccessPolicy access;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final PersonalEvaluationRepository evaluations;
    private final UnitEvaluationRepository unitEvaluations;
    private final EmulationDossierRepository dossiers;
    private final fit.iuh.evaluation.repository.PartyCellReviewRepository partyReviews;
    private final SchoolReviewService schoolReview;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    /** Một đơn vị: số cán bộ phải kê khai, đã nộp, đơn vị đã duyệt, đã bình xét; trạng thái Mẫu 07 và hồ sơ thi đua. */
    public record UnitRow(String id, String name, int staff, int submitted, int approved, int reviewed,
                          String unitEvaluationStatus, String dossierStatus) {}

    /**
     * staff: cán bộ phải kê khai (isEvaluatedStaff); notStarted: chưa tạo hồ sơ. byStatus: trạng thái hồ sơ cá nhân.
     * ratings: xếp loại mới nhất (trường > đơn vị > tự xếp) của hồ sơ đã nộp. titles: danh hiệu đăng ký trên hồ sơ đã nộp.
     */
    public record Statistics(int staff, int notStarted, Map<String, Long> byStatus, Map<String, Long> ratings,
                             Map<String, Long> titles, List<UnitRow> units, List<Person> followUps, Quota quota,
                             List<SubmittedRow> submittedList, UnitResult unitResult) {
        Statistics withQuota(Quota q) {
            return new Statistics(staff, notStarted, byStatus, ratings, titles, units, followUps, q, submittedList, unitResult);
        }
    }

    /** Chỉ trang đơn vị: từng hồ sơ đã nộp — tự xếp loại, danh hiệu đăng ký, đơn vị xếp loại, trường xếp loại, trạng thái. */
    public record SubmittedRow(String fullName, String personalId, String selfRating, List<String> titles,
                               String unitRating, String schoolRating, String status) {}

    /** Chỉ trang đơn vị: đơn vị tự đánh giá (Mẫu 07) + danh hiệu tập thể đề nghị, so với kết quả Nhà trường duyệt. */
    public record UnitResult(String proposedRating, String titleProposed, String schoolRating, String schoolTitle,
                             String unitEvaluationStatus, String dossierStatus) {}

    /** Người cần đôn đốc (chỉ trang đơn vị): NOT_STARTED chưa tạo hồ sơ, DRAFT, RETURNED, WAITING chờ đơn vị duyệt. */
    public record Person(String userId, String fullName, String personalId, String category, String evaluationId, String note) {}

    /** Trần CSTĐCS toàn trường (chỉ trang toàn trường): ldtt LĐTT được công nhận, ceiling = 20%, groupA khoa đề nghị; ready = hết hồ sơ chờ thẩm định. */
    public record Quota(boolean ready, int ldtt, int ceiling, int groupA) {}

    /** Chi bộ: Đảng viên quản lý cần nhận xét (Mẫu 03) trong các chi bộ mình phụ trách. */
    public record PartyRow(String evaluationId, String fullName, String personalId, String departmentName, boolean submitted, boolean reviewed) {}

    private static final Set<PersonalEvaluationStatus> NOT_SUBMITTED =
            EnumSet.of(PersonalEvaluationStatus.DRAFT, PersonalEvaluationStatus.RETURNED);
    private static final Set<PersonalEvaluationStatus> APPROVED =
            EnumSet.of(PersonalEvaluationStatus.UNIT_APPROVED, PersonalEvaluationStatus.UNIT_REVIEWED, PersonalEvaluationStatus.FINAL_APPROVED);
    private static final Set<PersonalEvaluationStatus> REVIEWED =
            EnumSet.of(PersonalEvaluationStatus.UNIT_REVIEWED, PersonalEvaluationStatus.FINAL_APPROVED);

    /** Số liệu trong một transaction (isEvaluatedStaff đọc roles); trần CSTĐCS tính riêng để lỗi ở đó không làm hỏng số liệu. */
    public Statistics statistics(String periodId, String departmentId) {
        Statistics base = tx.execute(st -> compute(periodId, departmentId));
        boolean wholeSchool = (access.isSchool() || access.has(EvaluationAccessPolicy.COUNCIL)) && (departmentId == null || departmentId.isBlank());
        if (base == null || !wholeSchool) return base;
        try {
            var pool = schoolReview.pool(periodId);
            return base.withQuota(new Quota(pool.ready(), pool.ldtt(), pool.ceiling(), pool.groupA()));
        } catch (RuntimeException ignored) {
            return base; // chưa có hồ sơ khoa nào → không có số liệu trần
        }
    }

    private Statistics compute(String periodId, String departmentId) {
        boolean school = access.isSchool() || access.has(EvaluationAccessPolicy.COUNCIL);
        if (!school) {
            if (!access.has(EvaluationAccessPolicy.UNIT))
                throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ lãnh đạo đơn vị và Nhà trường xem được số liệu tổng hợp.");
            departmentId = EvaluationAccessPolicy.departmentOf(access.currentUser());
            if (departmentId == null) throw new AppException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa thuộc đơn vị nào.");
        }
        String dept = departmentId == null || departmentId.isBlank() ? null : departmentId;

        List<User> staff = (dept == null ? users.findAll() : users.findByDepartment_Id(dept)).stream()
                .filter(User::isEvaluatedStaff).toList();
        Map<String, String> deptOfUser = new HashMap<>();
        staff.forEach(u -> deptOfUser.put(u.getId(), EvaluationAccessPolicy.departmentOf(u)));
        List<PersonalEvaluation> evs = evaluations.findByPeriodId(periodId).stream()
                .filter(e -> deptOfUser.containsKey(e.getUserId())).toList();

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (PersonalEvaluationStatus s : PersonalEvaluationStatus.values()) byStatus.put(s.name(), 0L);
        evs.forEach(e -> byStatus.merge(e.getStatus().name(), 1L, Long::sum));

        List<PersonalEvaluation> submitted = evs.stream().filter(e -> !NOT_SUBMITTED.contains(e.getStatus())).toList();
        Map<String, Long> ratings = submitted.stream()
                .map(e -> e.getSchoolRating() != null ? e.getSchoolRating() : e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating())
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Enum::name, LinkedHashMap::new, Collectors.counting()));
        Map<String, Long> titles = new LinkedHashMap<>();
        for (PersonalEvaluation e : submitted) {
            String json = e.getRegisteredTitlesJson();
            if (json == null) continue;
            for (String t : registeredTitle(json)) titles.merge(t, 1L, Long::sum);
        }

        // theo đơn vị
        Map<String, List<User>> staffByDept = staff.stream().filter(u -> deptOfUser.get(u.getId()) != null)
                .collect(Collectors.groupingBy(u -> deptOfUser.get(u.getId())));
        Map<String, List<PersonalEvaluation>> evsByDept = evs.stream().filter(e -> deptOfUser.get(e.getUserId()) != null)
                .collect(Collectors.groupingBy(e -> deptOfUser.get(e.getUserId())));
        Map<String, String> unitStatus = unitEvaluations.findByPeriodId(periodId).stream()
                .collect(Collectors.toMap(u -> u.getDepartmentId(), u -> u.getStatus().name(), (a, b) -> a));
        Map<String, String> dossierStatus = dossiers.findByPeriodId(periodId).stream()
                .collect(Collectors.toMap(d -> d.getDepartmentId(), d -> d.getStatus().name(), (a, b) -> a));
        Map<String, Department> deptById = departments.findAllById(staffByDept.keySet()).stream()
                .collect(Collectors.toMap(Department::getId, Function.identity()));
        List<UnitRow> units = staffByDept.entrySet().stream().map(en -> {
            List<PersonalEvaluation> list = evsByDept.getOrDefault(en.getKey(), List.of());
            Department d = deptById.get(en.getKey());
            return new UnitRow(en.getKey(), d == null ? en.getKey() : d.getDepartmentName(), en.getValue().size(),
                    (int) list.stream().filter(e -> !NOT_SUBMITTED.contains(e.getStatus())).count(),
                    (int) list.stream().filter(e -> APPROVED.contains(e.getStatus())).count(),
                    (int) list.stream().filter(e -> REVIEWED.contains(e.getStatus())).count(),
                    unitStatus.get(en.getKey()), dossierStatus.get(en.getKey()));
        }).sorted(Comparator.comparing(UnitRow::name)).toList();

        // đơn vị: tên người cần đôn đốc (kể cả bị trả về), danh sách hồ sơ đã nộp, kết quả đơn vị
        List<Person> followUps = List.of();
        List<SubmittedRow> submittedList = List.of();
        UnitResult unitResult = null;
        if (!school) {
            Map<String, PersonalEvaluation> evByUser = evs.stream().collect(Collectors.toMap(PersonalEvaluation::getUserId, e -> e, (a, b) -> a));
            List<Person> list = new ArrayList<>();
            for (User u : staff) {
                PersonalEvaluation e = evByUser.get(u.getId());
                String cat = e == null ? "NOT_STARTED"
                        : e.getStatus() == PersonalEvaluationStatus.DRAFT ? "DRAFT"
                        : e.getStatus() == PersonalEvaluationStatus.RETURNED ? "RETURNED"
                        : e.getStatus() == PersonalEvaluationStatus.SUBMITTED || e.getStatus() == PersonalEvaluationStatus.PARTY_REVIEWED ? "WAITING"
                        : null;
                if (cat != null) list.add(new Person(u.getId(), u.getFullName(), u.getPersonalId(), cat,
                        e == null ? null : e.getId(), e == null ? null : e.getReturnReason()));
            }
            list.sort(Comparator.comparing(Person::category).thenComparing(Person::fullName, Comparator.nullsLast(Comparator.naturalOrder())));
            followUps = list;
            Map<String, User> userById = staff.stream().collect(Collectors.toMap(User::getId, Function.identity()));
            submittedList = submitted.stream().map(e -> {
                User u = userById.get(e.getUserId());
                String json = e.getRegisteredTitlesJson() == null ? "" : e.getRegisteredTitlesJson();
                return new SubmittedRow(u == null ? e.getUserId() : u.getFullName(), u == null ? null : u.getPersonalId(),
                        name(e.getSelfRating()), registeredTitle(json),
                        name(e.getUnitRating()), name(e.getSchoolRating()), e.getStatus().name());
            }).sorted(Comparator.comparing(SubmittedRow::fullName, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
            var ue = unitEvaluations.findByPeriodIdAndDepartmentId(periodId, dept).orElse(null);
            var ds = dossiers.findByPeriodIdAndDepartmentId(periodId, dept).orElse(null);
            unitResult = new UnitResult(ue == null ? null : name(ue.getProposedRating()), ds == null ? null : ds.getUnitTitleProposed(),
                    ue == null ? null : name(ue.getAppraisalRating()), ds == null ? null : ds.getSchoolCollectiveTitle(),
                    ue == null ? null : ue.getStatus().name(), ds == null ? null : ds.getStatus().name());
        }
        return new Statistics(staff.size(), staff.size() - evs.size(), byStatus, ratings, titles, units, followUps, null, submittedList, unitResult);
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    @Transactional(readOnly = true)
    public List<PartyRow> party(String periodId) {
        Set<String> cells = access.partyCellsOf(access.currentUser());
        if (cells.isEmpty()) throw new AppException(ErrorCode.UNAUTHORIZED, "Bạn không phụ trách chi bộ nào.");
        List<PersonalEvaluation> need = evaluations.findByPeriodIdAndPartyCellIdIn(periodId, cells).stream()
                .filter(EvaluationAccessPolicy::needsPartyReview).toList();
        Set<String> reviewed = partyReviews.findByEvaluation_IdIn(need.stream().map(PersonalEvaluation::getId).toList()).stream()
                .map(r -> r.getEvaluation().getId()).collect(Collectors.toSet());
        Map<String, User> byId = users.findAllById(need.stream().map(PersonalEvaluation::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return need.stream().filter(e -> byId.get(e.getUserId()) == null || byId.get(e.getUserId()).isEvaluatedStaff()).map(e -> {
            User u = byId.get(e.getUserId());
            boolean submitted = !NOT_SUBMITTED.contains(e.getStatus());
            return new PartyRow(e.getId(), u == null ? e.getUserId() : u.getFullName(), u == null ? null : u.getPersonalId(),
                    u == null || u.getDepartment() == null ? null : u.getDepartment().getDepartmentName(), submitted, reviewed.contains(e.getId()));
        }).sorted(Comparator.comparing(PartyRow::reviewed).thenComparing(PartyRow::fullName, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** Danh hiệu đăng ký hiển thị: danh hiệu cao nhất — đăng ký CSTĐCS (hồ sơ lưu kèm LĐTT) chỉ tính là CSTĐCS. */
    static List<String> registeredTitle(String json) {
        if (json == null) return List.of();
        if (json.contains("TITLE_CSTDCS")) return List.of("TITLE_CSTDCS");
        return json.contains("TITLE_LDTT_CN") ? List.of("TITLE_LDTT_CN") : List.of();
    }
}
