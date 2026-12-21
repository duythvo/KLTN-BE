package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Lấy dữ liệu nguồn cho cả biểu mẫu trong một ngữ cảnh đã kiểm quyền, mọi cột cùng một sáng kiến.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TemplateSourceResolver {
    private final EntityManager em;
    private final UserRepository users;
    private final ObjectMapper json;
    private static final Set<String> GLOBAL = Set.of("ADMIN", "QUAN_TRI_VIEN_QLKH_HTQT");
    private static final Set<String> FACULTY = Set.of("QUAN_TRI_VIEN_KHOA");
    private static final Pattern TOKEN = Pattern.compile("\\{([^{}]+)\\}");

    /** Một vấn đề khi lấy dữ liệu nguồn: đường dẫn ô, thông báo, và ô đó có bắt buộc không. */
    public record Issue(String path, String message, boolean required) {}

    /**
     * Kết quả lấy dữ liệu nguồn: giá trị đã gộp, ngữ cảnh dùng, cảnh báo và các ô bị khóa (lấy từ
     * nguồn, người dùng không sửa được).
     */
    public record Resolved(
            Map<String, Object> values,
            SourceContext context,
            List<Issue> warnings,
            List<String> lockedPaths) {}

    /** Một lựa chọn (id, tên) cho ô chọn sáng kiến. */
    public record Option(String id, String name) {}

    /** Biểu mẫu v3 có thể làm nguồn cho biểu mẫu khác. */
    public record TemplateOption(
            String id, String name, String roundId, List<MarkerFieldSchema> fields) {}

    /** Một tiêu chí chấm có thể làm nguồn. */
    public record CriterionOption(String id, String name, Integer maxScore) {}

    /** Danh mục nguồn cho trình soạn biểu mẫu: các biểu mẫu khác và tiêu chí chấm của đợt. */
    public record Catalog(List<TemplateOption> templates, List<CriterionOption> criteria) {}

    /** Có trường nào (kể cả cột bảng) lấy dữ liệu từ nguồn không. */
    public boolean dynamic(List<MarkerFieldSchema> fields) {
        return fields != null
                && fields.stream()
                        .anyMatch(
                                f ->
                                        f.source() != null
                                                || f.columns() != null && dynamic(f.columns()));
    }

    /** Schema trường đã lưu của một phiên bản. */
    public List<MarkerFieldSchema> fields(TemplateVersion version) {
        return Arrays.asList(json.readValue(version.getFieldsV2Json(), MarkerFieldSchema[].class));
    }

    private User actor() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) throw new AppException(ErrorCode.UNAUTHORIZED);
        return users.findByPersonalId(auth.getName())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    private boolean role(User user, Set<String> names) {
        return user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> names.contains(r.getName()));
    }

    private String department(User user) {
        return user.getDepartment() == null ? null : user.getDepartment().getId();
    }

    private void authorize(User actor, Innovation innovation) {
        boolean owner =
                innovation.getUser() != null
                        && Objects.equals(actor.getId(), innovation.getUser().getId());
        boolean coauthor =
                innovation.getCoInnovation() != null
                        && innovation.getCoInnovation().stream()
                                .anyMatch(
                                        c ->
                                                c.getUser() != null
                                                        && Objects.equals(
                                                                c.getUser().getId(),
                                                                actor.getId()));
        if (!owner
                && !coauthor
                && !role(actor, GLOBAL)
                && !(role(actor, FACULTY)
                        && department(actor) != null
                        && innovation.getUser() != null
                        && Objects.equals(department(actor), department(innovation.getUser()))))
            throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    private String scopeDepartment(User actor, String requested) {
        if (role(actor, GLOBAL)) return requested;
        if (requested != null && !Objects.equals(requested, department(actor)))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        if (role(actor, FACULTY) && department(actor) == null)
            throw new AppException(ErrorCode.UNAUTHORIZED);
        return role(actor, FACULTY) ? department(actor) : null;
    }

    private List<Innovation> innovations(
            User actor, String roundId, String departmentId, FieldSource filter) {
        if (roundId == null || roundId.isBlank()) throw fail("Vui lòng chọn đợt sáng kiến.");
        String scope = scopeDepartment(actor, departmentId);
        String query =
                "select i from Innovation i left join fetch i.user u left join fetch u.department left join fetch i.innovationRound r where r.id=:round";
        if (scope != null) query += " and u.department.id=:department";
        if (!role(actor, GLOBAL) && !role(actor, FACULTY)) query += " and u.id=:author";
        if (filter != null && filter.isScore() != null) query += " and i.isScore=:scored";
        query += " and i.status in :states order by i.createdAt, i.id";
        var q = em.createQuery(query, Innovation.class).setParameter("round", roundId);
        if (scope != null) q.setParameter("department", scope);
        if (!role(actor, GLOBAL) && !role(actor, FACULTY)) q.setParameter("author", actor.getId());
        if (filter != null && filter.isScore() != null) q.setParameter("scored", filter.isScore());
        var statuses =
                filter == null || filter.statuses() == null
                        ? Arrays.stream(InnovationStatus.values())
                                .filter(s -> s != InnovationStatus.DRAFT)
                                .toList()
                        : filter.statuses().stream().map(InnovationStatus::valueOf).toList();
        q.setParameter("states", statuses);
        var rows = q.getResultList();
        warmAuthors(rows);
        return rows;
    }

    private void warmAuthors(List<Innovation> innovations) {
        if (innovations.isEmpty()) return;
        em.createQuery(
                        "select distinct i from Innovation i left join fetch i.coInnovation c left join fetch c.user u left join fetch u.department where i.id in :ids",
                        Innovation.class)
                .setParameter("ids", innovations.stream().map(Innovation::getId).toList())
                .getResultList();
    }

    /** Các sáng kiến người đang đăng nhập được chọn làm nguồn (theo đợt / khoa). */
    public List<Option> innovationOptions(String roundId, String departmentId) {
        return innovations(actor(), roundId, departmentId, null).stream()
                .map(i -> new Option(i.getId(), i.getInnovationName()))
                .toList();
    }

    /**
     * Kiểm tra cấu hình nguồn của schema: nguồn tồn tại, đúng kiểu, không tham chiếu vòng giữa các
     * biểu mẫu.
     */
    public void validateConfiguration(
            String templateId, List<MarkerFieldSchema> schema, String roundId) {
        Map<String, List<MarkerFieldSchema>> schemas = new HashMap<>();
        String root = templateId == null ? "__new__" : templateId;
        schemas.put(root, schema);
        for (var field : schema) {
            if (isSystem(field))
                throw fail(
                        "Nguồn \"Dữ liệu hệ thống\" (đánh giá viên chức) không còn được hỗ trợ: "
                                + field.name());
            if (field.columns() != null
                    && field.columns().stream().anyMatch(TemplateSourceResolver::isSystem))
                throw fail(
                        "Cột lấy dữ liệu hệ thống chỉ dùng trong bảng lấy danh sách hệ thống: "
                                + field.name());
            boolean authorTable = field.source() != null && "authors".equals(field.source().kind());
            if (field.source() != null && "author".equals(field.source().kind()))
                throw fail(
                        "Thuộc tính tác giả chỉ dùng cho cột của bảng lấy danh sách tác giả: "
                                + field.name());
            if (field.columns() != null)
                for (var child : field.columns())
                    if (child.source() != null
                            && "author".equals(child.source().kind())
                            && !authorTable)
                        throw fail(
                                "Cột lấy thuộc tính tác giả chỉ dùng trong bảng lấy danh sách tác giả: "
                                        + field.name());
            checkReference(root, field, roundId, schemas, new HashSet<>());
            if (field.columns() != null)
                for (var child : field.columns())
                    checkReference(root, child, roundId, schemas, new HashSet<>());
        }
    }

    private void checkReference(
            String templateId,
            MarkerFieldSchema field,
            String roundId,
            Map<String, List<MarkerFieldSchema>> schemas,
            Set<String> visiting) {
        var source = field.source();
        if (source == null) return;
        if ("score".equals(source.kind()) && "criterion".equals(source.key())) {
            boolean byName =
                    source.params() != null
                            && source.params().get("criterionName") != null
                            && !source.params().get("criterionName").isBlank();
            if ((source.criterionId() == null || source.criterionId().isBlank()) && !byName)
                throw fail("Vui lòng chọn tiêu chí cha.");
            if (roundId != null) {
                var round = em.find(InnovationRound.class, roundId);
                if (criterionId(source, CouncilScoringRules.criteria(round)) == null)
                    throw fail("Chọn lại tiêu chí cha theo đợt sáng kiến.");
            }
        }
        if (!"reference".equals(source.kind())) return;
        String node = templateId + ":" + field.name();
        if (!visiting.add(node)) throw fail("Cấu hình có tham chiếu vòng: " + field.label());
        try {
            var schema =
                    schemas.computeIfAbsent(
                            source.templateId(),
                            id -> {
                                var latest =
                                        em.createQuery(
                                                        "select v from TemplateVersion v join fetch v.formTemplate t where t.id=:id order by v.versionNumber desc",
                                                        TemplateVersion.class)
                                                .setParameter("id", id)
                                                .setMaxResults(1)
                                                .getResultList();
                                if (latest.isEmpty()) throw fail("Không tìm thấy mẫu tham chiếu.");
                                var template = latest.getFirst().getFormTemplate();
                                if (template.getInnovationRound() != null
                                        && roundId != null
                                        && !roundId.equals(template.getInnovationRound().getId()))
                                    throw fail("Mẫu tham chiếu phải thuộc cùng đợt hoặc thư viện.");
                                TemplateEngines.requireV3(latest.getFirst());
                                return fields(latest.getFirst());
                            });
            for (String path : source.paths()) {
                var parts = path.split("\\.");
                var parent =
                        schema.stream()
                                .filter(f -> f.name().equals(parts[0]))
                                .findFirst()
                                .orElseThrow(() -> fail("Mẫu nguồn không có biến " + path));
                var target =
                        parts.length == 1
                                ? parent
                                : parent.columns() == null
                                        ? null
                                        : parent.columns().stream()
                                                .filter(f -> f.name().equals(parts[1]))
                                                .findFirst()
                                                .orElse(null);
                if (target == null || Set.of("table", "repeat").contains(target.type()))
                    throw fail("Chọn một biến hoặc cột của mẫu nguồn: " + path);
                if (parts.length > 1 && parent.source() != null)
                    throw fail("Không tham chiếu bảng tổng hợp từ bảng tổng hợp khác.");
                if (source.paths().size() == 1
                        && source.displayFormat() == null
                        && !Set.of("text", "textarea").contains(field.type())
                        && !field.type().equals(target.type()))
                    throw fail("Kiểu biến tham chiếu không tương thích: " + field.label());
                checkReference(source.templateId(), target, roundId, schemas, visiting);
            }
        } finally {
            visiting.remove(node);
        }
    }

    /** Danh mục nguồn của đợt (biểu mẫu v3 bản mới nhất, tiêu chí chấm). */
    public Catalog catalog(String roundId) {
        actor();
        var versions =
                em.createQuery(
                                "select v from TemplateVersion v join fetch v.formTemplate t left join fetch t.innovationRound where v.engineVersion='v3' and v.versionNumber=(select max(v2.versionNumber) from TemplateVersion v2 where v2.formTemplate=t) and (t.innovationRound is null or t.innovationRound.id=:round)",
                                TemplateVersion.class)
                        .setParameter("round", roundId)
                        .getResultList();
        var templates =
                versions.stream()
                        .map(
                                v ->
                                        new TemplateOption(
                                                v.getFormTemplate().getId(),
                                                v.getFormTemplate().getName(),
                                                v.getFormTemplate().getInnovationRound() == null
                                                        ? null
                                                        : v.getFormTemplate()
                                                                .getInnovationRound()
                                                                .getId(),
                                                fields(v)))
                        .toList();
        var round = roundId == null ? null : em.find(InnovationRound.class, roundId);
        var criteria =
                CouncilScoringRules.criteria(round).stream()
                        .sorted(
                                Comparator.comparing(ScoringCriteria::getName)
                                        .thenComparing(ScoringCriteria::getId))
                        .map(c -> new CriterionOption(c.getId(), c.getName(), c.getMaxScore()))
                        .toList();
        return new Catalog(templates, criteria);
    }

    static boolean isSystem(MarkerFieldSchema field) {
        return field.source() != null && "system".equals(field.source().kind());
    }

    /**
     * Lấy dữ liệu nguồn cho mọi ô của biểu mẫu trong ngữ cảnh đã kiểm quyền, gộp với giá trị đã
     * nhập.
     */
    public Resolved resolve(
            TemplateVersion version, Map<String, Object> input, SourceContext requested) {
        var user = actor();
        var fields = fields(version);
        SourceContext ctx =
                requested == null ? new SourceContext(null, null, null, null) : requested;
        var bound = version.getFormTemplate().getInnovationRound();
        String roundId = ctx.roundId() == null && bound != null ? bound.getId() : ctx.roundId();
        if (bound != null && roundId != null && !bound.getId().equals(roundId))
            throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
        String dept = scopeDepartment(user, ctx.departmentId());
        Innovation current =
                ctx.innovationId() == null ? null : em.find(Innovation.class, ctx.innovationId());
        if (ctx.innovationId() != null && current == null)
            throw new AppException(ErrorCode.INNOVATION_NOT_FOUND);
        if (current != null) {
            warmAuthors(List.of(current));
            authorize(user, current);
            if (current.getInnovationRound() == null)
                throw new AppException(ErrorCode.INNOVATION_ROUND_REQUIRED);
            String ownRound = current.getInnovationRound().getId();
            if (roundId != null && !roundId.equals(ownRound))
                throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
            roundId = ownRound;
        }
        var session = new Session(user, roundId, dept, ctx.rowBindings());
        var datasets = new LinkedHashMap<String, List<Innovation>>();
        for (var field : fields)
            if (field.source() != null && "innovations".equals(field.source().kind())) {
                var source = field.source();
                if (source.roundId() != null
                        && roundId != null
                        && !source.roundId().equals(roundId))
                    throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
                String effectiveRound = source.roundId() == null ? roundId : source.roundId();
                var rows = innovations(user, effectiveRound, dept, source);
                if (ctx.innovationIds() != null && !ctx.innovationIds().isEmpty()) {
                    // chỉ các sáng kiến người dùng đã chọn
                    // (vẫn trong phạm vi quyền + bộ lọc của biến), theo thứ tự đã chọn
                    Map<String, Innovation> byId = new HashMap<>();
                    rows.forEach(i -> byId.put(i.getId(), i));
                    var picked =
                            ctx.innovationIds().stream()
                                    .distinct()
                                    .map(byId::get)
                                    .filter(Objects::nonNull)
                                    .toList();
                    if (picked.size() < ctx.innovationIds().stream().distinct().count())
                        session.issues.add(
                                new Issue(
                                        field.name(),
                                        (ctx.innovationIds().stream().distinct().count()
                                                        - picked.size())
                                                + " sáng kiến đã chọn không thuộc đợt / đơn vị hoặc không đúng trạng thái của biểu mẫu nên không được đưa vào.",
                                        false));
                    rows = picked;
                }
                datasets.put(field.name(), rows);
            }
        var authorSets = new LinkedHashMap<String, List<Author>>();
        for (var field : fields)
            if (field.source() != null && "authors".equals(field.source().kind()))
                authorSets.put(field.name(), authors(current, user));
        var all = new LinkedHashMap<String, Innovation>();
        if (current != null) all.put(current.getId(), current);
        datasets.values().forEach(rows -> rows.forEach(i -> all.put(i.getId(), i)));
        session.load(new ArrayList<>(all.values()));
        Map<String, Object> values = new LinkedHashMap<>();
        if (input != null) values.putAll(input);
        for (var field : fields) {
            var people = authorSets.get(field.name());
            var list = datasets.get(field.name());
            if (people != null) {
                // một dòng một tác giả (chính trước, rồi đồng tác giả);
                // ô có dữ liệu thì khóa, ô thiếu dữ liệu để người nộp nhập
                List<Map<String, Object>> rows = new ArrayList<>();
                var previous = values.get(field.name()) instanceof List<?> l ? l : List.of();
                var ids =
                        ctx.rowBindings() == null
                                ? List.<String>of()
                                : ctx.rowBindings().getOrDefault(field.name(), List.of());
                Map<String, Map<String, Object>> manual = new HashMap<>();
                for (int n = 0; n < Math.min(ids.size(), previous.size()); n++)
                    if (previous.get(n) instanceof Map<?, ?> m) manual.put(ids.get(n), copy(m));
                for (int n = 0; n < people.size(); n++) {
                    var author = people.get(n);
                    var row = manual.getOrDefault(author.id(), new LinkedHashMap<>());
                    for (var column : field.columns()) {
                        if (column.source() == null || !"author".equals(column.source().kind()))
                            continue;
                        String path = field.name() + "." + n + "." + column.name();
                        Object value = author.value(column.source().key(), n + 1);
                        if (value != null && !(value instanceof String str && str.isBlank())) {
                            row.put(
                                    column.name(),
                                    Set.of("text", "textarea").contains(column.type())
                                            ? String.valueOf(value)
                                            : value);
                            session.locked.add(path);
                        } else if (Boolean.TRUE.equals(column.required())
                                && MarkerValueValidator.empty(row.get(column.name()))) {
                            session.issues.add(
                                    new Issue(
                                            path,
                                            "Nhập " + column.label() + " của " + author.fullName(),
                                            true));
                        }
                    }
                    rows.add(row);
                }
                values.put(field.name(), rows);
                session.bindings.put(field.name(), people.stream().map(Author::id).toList());
                session.locked.add(field.name() + ".$rows");
            } else if (list != null) {
                List<Map<String, Object>> rows = new ArrayList<>();
                var previous = values.get(field.name()) instanceof List<?> l ? l : List.of();
                var ids =
                        ctx.rowBindings() == null
                                ? List.<String>of()
                                : ctx.rowBindings().getOrDefault(field.name(), List.of());
                Map<String, Map<String, Object>> manual = new HashMap<>();
                for (int n = 0; n < Math.min(ids.size(), previous.size()); n++)
                    if (previous.get(n) instanceof Map<?, ?> m) manual.put(ids.get(n), copy(m));
                for (int n = 0; n < list.size(); n++) {
                    var innovation = list.get(n);
                    var row = manual.getOrDefault(innovation.getId(), new LinkedHashMap<>());
                    for (var column : field.columns())
                        if (column.source() != null || column.smartType() != null) {
                            String path = field.name() + "." + n + "." + column.name();
                            row.put(
                                    column.name(),
                                    session.value(
                                            column, innovation, n + 1, path, new HashSet<>()));
                        }
                    rows.add(row);
                }
                values.put(field.name(), rows);
                session.bindings.put(field.name(), list.stream().map(Innovation::getId).toList());
                session.locked.add(field.name() + ".$rows");
            } else if (field.source() != null || field.smartType() != null) {
                values.put(
                        field.name(),
                        session.value(field, current, 1, field.name(), new HashSet<>()));
            } else if (field.columns() != null
                    && values.get(field.name()) instanceof List<?> listValues) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (int n = 0; n < listValues.size(); n++) {
                    var row =
                            listValues.get(n) instanceof Map<?, ?> m
                                    ? copy(m)
                                    : new LinkedHashMap<String, Object>();
                    for (var child : field.columns())
                        if (child.source() != null || child.smartType() != null)
                            row.put(
                                    child.name(),
                                    session.value(
                                            child,
                                            current,
                                            n + 1,
                                            field.name() + "." + n + "." + child.name(),
                                            new HashSet<>()));
                    rows.add(row);
                }
                values.put(field.name(), rows);
            }
        }
        return new Resolved(
                values,
                new SourceContext(
                        current == null ? null : current.getId(),
                        roundId,
                        dept,
                        session.bindings,
                        null,
                        null,
                        null,
                        null,
                        ctx.innovationIds()),
                session.issues,
                session.locked);
    }

    /** Một tác giả của sáng kiến (tác giả chính trước, rồi đồng tác giả theo thứ tự được thêm). */
    record Author(
            String id,
            String role,
            String fullName,
            String departmentName,
            String email,
            String phoneNumber,
            String personalId,
            String contactInfo) {
        Object value(String key, int sequence) {
            return switch (key) {
                case "sequence" -> sequence;
                case "fullName" -> fullName;
                case "role" -> role;
                case "departmentName" -> departmentName;
                case "email" -> email;
                case "phoneNumber" -> phoneNumber;
                case "personalId" -> personalId;
                case "contactInfo" -> contactInfo;
                default -> null;
            };
        }
    }

    /** Đồng tác giả theo thứ tự người dùng nhập; dữ liệu cũ chưa có thứ tự xếp sau. */
    static final Comparator<CoInnovation> BY_ENTRY_ORDER =
            Comparator.comparing(
                            CoInnovation::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                    .thenComparing(CoInnovation::getId, Comparator.nullsLast(String::compareTo));

    /**
     * Các tác giả của sáng kiến; không có sáng kiến (xem trước biểu mẫu) thì người đang đăng nhập
     * là tác giả chính.
     */
    static List<Author> authors(Innovation innovation, User actor) {
        List<Author> out = new ArrayList<>();
        User main = innovation == null ? actor : innovation.getUser();
        if (main != null)
            out.add(
                    new Author(
                            "user:" + main.getId(),
                            "Tác giả chính",
                            main.getFullName(),
                            main.getDepartment() == null
                                    ? null
                                    : main.getDepartment().getDepartmentName(),
                            main.getEmail(),
                            main.getPhoneNumber(),
                            main.getPersonalId(),
                            null));
        if (innovation != null && innovation.getCoInnovation() != null)
            innovation.getCoInnovation().stream()
                    .sorted(BY_ENTRY_ORDER)
                    .forEach(
                            c -> {
                                User u = c.getUser();
                                String dept =
                                        c.getCoInnovatorDepartmentName() != null
                                                        && !c.getCoInnovatorDepartmentName()
                                                                .isBlank()
                                                ? c.getCoInnovatorDepartmentName()
                                                : u != null && u.getDepartment() != null
                                                        ? u.getDepartment().getDepartmentName()
                                                        : null;
                                out.add(
                                        new Author(
                                                "co:" + c.getId(),
                                                "Đồng tác giả",
                                                u != null && u.getFullName() != null
                                                        ? u.getFullName()
                                                        : c.getCoInnovatorFullName(),
                                                dept,
                                                u == null ? null : u.getEmail(),
                                                u == null ? null : u.getPhoneNumber(),
                                                u == null ? null : u.getPersonalId(),
                                                c.getContactInfo()));
                            });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> copy(Map<?, ?> raw) {
        return new LinkedHashMap<>((Map<String, Object>) raw);
    }

    private final class Session {
        final User actor;
        final String roundId, departmentId;
        final Map<String, List<String>> bindings = new LinkedHashMap<>();
        final List<Issue> issues = new ArrayList<>();
        final List<String> locked = new ArrayList<>();
        final Map<String, GeneratedDocument> saved = new HashMap<>();
        final Map<String, List<ReviewScore>> scores = new HashMap<>();

        Session(
                User actor,
                String roundId,
                String departmentId,
                Map<String, List<String>> previous) {
            this.actor = actor;
            this.roundId = roundId;
            this.departmentId = departmentId;
        }

        void load(List<Innovation> innovations) {
            if (innovations.isEmpty()) return;
            var ids = innovations.stream().map(Innovation::getId).toList();
            var docs =
                    em.createQuery(
                                    "select d from GeneratedDocument d join fetch d.formTemplate join fetch d.templateVersion where d.innovation.id in :ids order by d.createdAt desc, d.id desc",
                                    GeneratedDocument.class)
                            .setParameter("ids", ids)
                            .getResultList();
            for (var d : docs)
                saved.putIfAbsent(d.getInnovation().getId() + ":" + d.getFormTemplate().getId(), d);
            var votes =
                    em.createQuery(
                                    "select s from ReviewScore s join fetch s.councilMember m join fetch m.council c join fetch m.user where s.innovation.id in :ids and c.status<>:status and c.innovationRound=s.innovation.innovationRound and exists (select ci.id from CouncilInnovation ci where ci.council=c and ci.innovation=s.innovation)",
                                    ReviewScore.class)
                            .setParameter("ids", ids)
                            .setParameter("status", CouncilStatus.CANCELLED)
                            .getResultList(); // điểm cả cấp Khoa và Trường (hội đồng chưa huỷ; bài
            // duyệt sớm khi hội đồng còn mở); score() lọc theo
            // cấp và đòi đủ phiếu
            for (var s : votes)
                scores.computeIfAbsent(s.getInnovation().getId(), k -> new ArrayList<>()).add(s);
        }

        Object value(
                MarkerFieldSchema field,
                Innovation innovation,
                int sequence,
                String path,
                Set<String> visiting) {
            locked.add(path);
            try {
                Object value = compute(field, innovation, sequence, path, visiting);
                if (value == null
                        || value instanceof String str && str.isBlank()
                        || value instanceof Collection<?> c && c.isEmpty()) {
                    issues.add(
                            new Issue(
                                    path,
                                    "Thiếu dữ liệu nguồn: " + field.label(),
                                    Boolean.TRUE.equals(field.required())));
                    return null;
                }
                return Set.of("text", "textarea").contains(field.type()) ? text(value) : value;
            } catch (MarkerTemplateValidationException e) {
                issues.add(new Issue(path, e.getMessage(), Boolean.TRUE.equals(field.required())));
                return null;
            }
        }

        Object compute(
                MarkerFieldSchema field,
                Innovation innovation,
                int sequence,
                String path,
                Set<String> visiting) {
            FieldSource source = field.source();
            if (source == null) {
                if ("current_date".equals(field.smartType()))
                    return fit.iuh.innovation.service.innovation.support.InnovationSchedule.today()
                            .toString();
                if ("academic_year".equals(field.smartType())) {
                    if (innovation != null && innovation.getInnovationRound() != null)
                        return innovation.getInnovationRound().getAcedamicYear();
                    var date =
                            fit.iuh.innovation.service.innovation.support.InnovationSchedule
                                    .today();
                    int year = date.getMonthValue() >= 8 ? date.getYear() : date.getYear() - 1;
                    return year + "-" + (year + 1);
                }
                source =
                        new FieldSource(
                                "user_data".equals(field.smartType()) ? "user" : "innovation",
                                field.userFieldKey(),
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null);
            }
            return switch (source.kind()) {
                case "user" ->
                        userValue(innovation == null ? actor : innovation.getUser(), source.key());
                case "innovation" ->
                        "isScore".equals(source.key()) && "checkbox".equals(field.type())
                                ? innovation == null ? null : innovation.isScore()
                                : innovationValue(innovation, source.key(), sequence);
                case "reference" -> reference(field, source, innovation, path, visiting);
                case "score" -> score(source, innovation);
                default -> throw fail("Nguồn không hợp lệ.");
            };
        }

        Object reference(
                MarkerFieldSchema target,
                FieldSource source,
                Innovation innovation,
                String path,
                Set<String> visiting) {
            if (innovation == null) throw fail("Chọn sáng kiến để lấy dữ liệu tham chiếu.");
            var doc = saved.get(innovation.getId() + ":" + source.templateId());
            if (doc == null || doc.getInputValuesJson() == null)
                throw fail("Sáng kiến chưa có bản điền của mẫu nguồn.");
            Map<String, Object> input =
                    json.readValue(
                            doc.getInputValuesJson(),
                            new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
            var schema = fields(doc.getTemplateVersion());
            Map<String, Object> selected = new LinkedHashMap<>();
            for (String key : source.paths()) {
                String token = innovation.getId() + ":" + source.templateId() + ":" + key;
                if (!visiting.add(token)) throw fail("Tham chiếu vòng: " + key);
                try {
                    var parts = key.split("\\.");
                    var parent =
                            schema.stream()
                                    .filter(f -> f.name().equals(parts[0]))
                                    .findFirst()
                                    .orElseThrow(() -> fail("Mẫu nguồn không có biến " + key));
                    Object result;
                    if (parts.length == 1)
                        result =
                                parent.source() != null || parent.smartType() != null
                                        ? compute(parent, innovation, 1, path, visiting)
                                        : input.get(key);
                    else {
                        var column =
                                parent.columns() == null
                                        ? null
                                        : parent.columns().stream()
                                                .filter(f -> f.name().equals(parts[1]))
                                                .findFirst()
                                                .orElse(null);
                        if (column == null) throw fail("Mẫu nguồn không có cột " + key);
                        if (parent.source() != null)
                            throw fail(
                                    "Chỉ tham chiếu bảng nguồn thuộc cùng sáng kiến, không tham chiếu bảng tổng hợp.");
                        var list = input.get(parent.name()) instanceof List<?> l ? l : List.of();
                        List<Object> vals = new ArrayList<>();
                        for (Object row : list)
                            if (row instanceof Map<?, ?> map) {
                                var v =
                                        column.source() != null || column.smartType() != null
                                                ? compute(column, innovation, 1, path, visiting)
                                                : map.get(column.name());
                                if (v instanceof Collection<?> c) vals.addAll(c);
                                else if (v != null) vals.add(v);
                            }
                        result =
                                "file".equals(target.type())
                                        ? vals
                                        : vals.stream()
                                                .map(this::text)
                                                .collect(Collectors.joining("\n"));
                    }
                    if (result == null || result instanceof String s && s.isBlank())
                        throw fail("Thiếu giá trị tham chiếu: " + key);
                    selected.put(key, result);
                } finally {
                    visiting.remove(token);
                }
            }
            if (source.displayFormat() != null) {
                var matcher = TOKEN.matcher(source.displayFormat());
                var out = new StringBuffer();
                while (matcher.find())
                    matcher.appendReplacement(
                            out,
                            java.util.regex.Matcher.quoteReplacement(
                                    text(selected.get(matcher.group(1)))));
                matcher.appendTail(out);
                return out.toString();
            }
            Object result =
                    selected.size() == 1
                            ? selected.values().iterator().next()
                            : selected.values().stream()
                                    .map(this::text)
                                    .collect(Collectors.joining("\n"));
            return Set.of("text", "textarea").contains(target.type()) ? text(result) : result;
        }

        String text(Object value) {
            if (value instanceof List<?> l)
                return l.stream().map(this::text).collect(Collectors.joining("\n"));
            if (value instanceof Map<?, ?> m) return Objects.toString(m.get("fileName"), "");
            return Objects.toString(value, "");
        }

        Object score(FieldSource source, Innovation innovation) {
            if (innovation == null || !innovation.isScore()) return null;
            // Hội đồng Trường cũng chấm điểm (2026-12-08):
            // lấy điểm theo cấp; mẫu cũ không có tham số → cấp Khoa
            String level =
                    source.params() != null
                                    && "TRUONG".equalsIgnoreCase(source.params().get("level"))
                            ? "TRUONG"
                            : "KHOA";
            var all =
                    scores.getOrDefault(innovation.getId(), List.<ReviewScore>of()).stream()
                            .filter(
                                    s ->
                                            s.getCouncilMember()
                                                    .getCouncil()
                                                    .getReviewCouncilLevelEnum()
                                                    .name()
                                                    .equals(level))
                            .toList();
            var councils =
                    all.stream()
                            .map(s -> s.getCouncilMember().getCouncil())
                            .collect(Collectors.toMap(Council::getId, c -> c, (a, b) -> a));
            if (councils.size() != 1) return null;
            var council = councils.values().iterator().next();
            try {
                CouncilScoringRules.requireComplete(council, innovation, all);
            } catch (AppException incomplete) {
                return null;
            }
            var eligible = CouncilScoringRules.eligibleScores(council, innovation, all);
            if ("total".equals(source.key()))
                return rounded(
                        eligible.stream()
                                .mapToDouble(ReviewScore::getActualScore)
                                .average()
                                .orElseThrow());
            var criteria = CouncilScoringRules.criteria(innovation.getInnovationRound());
            if ("criterion".equals(source.key())) {
                String id = criterionId(source, criteria);
                if (id == null) throw fail("Chọn lại tiêu chí cha theo đợt sáng kiến.");
                return parentScore(id, eligible);
            }
            return criteria.stream()
                    .sorted(
                            Comparator.comparing(ScoringCriteria::getName)
                                    .thenComparing(ScoringCriteria::getId))
                    .map(c -> c.getName() + ": " + parentScore(c.getId(), eligible))
                    .collect(Collectors.joining("\n"));
        }

        BigDecimal parentScore(String id, List<ReviewScore> scores) {
            double total = 0;
            for (var score : scores) {
                var content = score.getContent();
                boolean found = false;
                if (content != null && content.get("criteriaScores") != null)
                    for (var entry : content.get("criteriaScores"))
                        if (id.equals(entry.path("id").asString())) {
                            found = true;
                            if (entry.get("subCriteriaScores") != null) {
                                for (var child : entry.get("subCriteriaScores"))
                                    total += child.path("score").asDouble();
                            } else if (entry.get("selectedLevelId") != null) {
                                String levelId = entry.get("selectedLevelId").asString();
                                var criterion =
                                        CouncilScoringRules.criteria(
                                                        score.getInnovation().getInnovationRound())
                                                .stream()
                                                .filter(c -> id.equals(c.getId()))
                                                .findFirst()
                                                .orElseThrow(
                                                        () ->
                                                                fail(
                                                                        "Không tìm thấy tiêu chí của phiếu."));
                                total +=
                                        criterion.getSubCriteria().stream()
                                                .filter(c -> levelId.equals(c.getId()))
                                                .findFirst()
                                                .orElseThrow(
                                                        () ->
                                                                fail(
                                                                        "Không tìm thấy mức đánh giá của phiếu."))
                                                .getMaxScore();
                            } else if (entry.get("score") != null)
                                total += entry.get("score").asDouble();
                            else throw fail("Phiếu chấm thiếu điểm tiêu chí cha.");
                        }
                if (!found) throw fail("Phiếu chấm thiếu dữ liệu tiêu chí cha.");
            }
            return rounded(total / scores.size());
        }
    }

    /**
     * Tiêu chí theo id; mẫu thư viện dùng tên (params.criterionName, khớp không phân biệt hoa
     * thường) vì id khác nhau giữa các đợt.
     */
    static String criterionId(FieldSource source, java.util.Collection<ScoringCriteria> criteria) {
        if (source.criterionId() != null && !source.criterionId().isBlank())
            return criteria.stream().anyMatch(c -> c.getId().equals(source.criterionId()))
                    ? source.criterionId()
                    : null;
        String name = source.params() == null ? null : source.params().get("criterionName");
        String byName = null;
        if (name != null && !name.isBlank()) {
            String wanted = norm(name);
            byName =
                    criteria.stream()
                            .filter(
                                    c ->
                                            c.getName() != null
                                                    && (norm(c.getName()).contains(wanted)
                                                            || wanted.contains(norm(c.getName()))))
                            .map(ScoringCriteria::getId)
                            .findFirst()
                            .orElse(null);
        }
        if (byName != null) return byName;
        // đợt đặt tên tiêu chí khác mẫu: lấy theo thứ tự tiêu chí cha
        // (params.criterionIndex, bắt đầu từ 1)
        String index = source.params() == null ? null : source.params().get("criterionIndex");
        if (index == null || !index.matches("[0-9]+")) return null;
        int n = Integer.parseInt(index);
        var ordered =
                criteria.stream()
                        .sorted(
                                Comparator.comparing(
                                                ScoringCriteria::getSortOrder,
                                                Comparator.nullsLast(Comparator.naturalOrder()))
                                        .thenComparing(
                                                ScoringCriteria::getName,
                                                Comparator.nullsLast(Comparator.naturalOrder())))
                        .toList();
        return n >= 1 && n <= ordered.size() ? ordered.get(n - 1).getId() : null;
    }

    private static String norm(String s) {
        return s.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static BigDecimal rounded(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }

    private Object userValue(User user, String key) {
        if (user == null) return null;
        return switch (key) {
            case "fullName" -> user.getFullName();
            case "email" -> user.getEmail();
            case "phoneNumber" -> user.getPhoneNumber();
            case "personalId" -> user.getPersonalId();
            case "departmentName" ->
                    user.getDepartment() == null ? null : user.getDepartment().getDepartmentName();
            default -> null;
        };
    }

    private static String withUnit(String name, Object unit) {
        return name == null
                ? ""
                : unit == null || String.valueOf(unit).isBlank() ? name : name + " – " + unit;
    }

    private Object innovationValue(Innovation i, String key, int sequence) {
        if (i == null) return null;
        return switch (key) {
            case "sequence" -> sequence;
            case "innovationName" -> i.getInnovationName();
            case "basicText" -> i.getBasicText();
            case "isScore" -> i.isScore() ? "Có chấm điểm" : "Không chấm điểm";
            case "authorName" -> i.getUser() == null ? null : i.getUser().getFullName();
            case "departmentName" ->
                    i.getUser() == null ? null : userValue(i.getUser(), "departmentName");
            case "academicYear" ->
                    i.getInnovationRound() == null
                            ? null
                            : i.getInnovationRound().getAcedamicYear();
            case "authors" -> {
                var names = new ArrayList<String>();
                if (i.getUser() != null && i.getUser().getFullName() != null)
                    names.add(i.getUser().getFullName());
                if (i.getCoInnovation() != null)
                    i.getCoInnovation().stream()
                            .sorted(BY_ENTRY_ORDER)
                            .forEach(
                                    c ->
                                            names.add(
                                                    c.getUser() != null
                                                            ? c.getUser().getFullName()
                                                            : c.getCoInnovatorFullName()));
                yield String.join("\n", names);
            }
            case "authorsWithUnit" -> {
                var lines = new ArrayList<String>();
                if (i.getUser() != null)
                    lines.add(
                            withUnit(
                                    i.getUser().getFullName(),
                                    userValue(i.getUser(), "departmentName")));
                if (i.getCoInnovation() != null)
                    i.getCoInnovation().stream()
                            .sorted(BY_ENTRY_ORDER)
                            .forEach(
                                    c ->
                                            lines.add(
                                                    withUnit(
                                                            c.getUser() != null
                                                                    ? c.getUser().getFullName()
                                                                    : c.getCoInnovatorFullName(),
                                                            c.getCoInnovatorDepartmentName() != null
                                                                            && !c.getCoInnovatorDepartmentName()
                                                                                    .isBlank()
                                                                    ? c
                                                                            .getCoInnovatorDepartmentName()
                                                                    : c.getUser() == null
                                                                            ? null
                                                                            : userValue(
                                                                                    c.getUser(),
                                                                                    "departmentName"))));
                yield String.join("\n", lines);
            }
            case "authorsInline" -> {
                var names = new ArrayList<String>();
                if (i.getUser() != null && i.getUser().getFullName() != null)
                    names.add(i.getUser().getFullName());
                if (i.getCoInnovation() != null)
                    i.getCoInnovation().stream()
                            .sorted(BY_ENTRY_ORDER)
                            .forEach(
                                    c ->
                                            names.add(
                                                    c.getUser() != null
                                                            ? c.getUser().getFullName()
                                                            : c.getCoInnovatorFullName()));
                yield String.join(", ", names);
            }
            case "roundName" ->
                    i.getInnovationRound() == null ? null : i.getInnovationRound().getName();
            case "status" -> i.getStatus() == null ? null : statusLabel(i.getStatus());
            case "result" ->
                    i.getStatus() == null
                            ? null
                            : switch (i.getStatus()) {
                                case KHOA_APPROVED, TRUONG_APPROVED, FINAL_APPROVED -> "Đạt";
                                case KHOA_REJECTED, TRUONG_REJECTED -> "Không đạt";
                                default -> null;
                            };
            default -> null;
        };
    }

    private String statusLabel(InnovationStatus s) {
        return switch (s) {
            case DRAFT -> "Bản nháp";
            case SUBMITTED -> "Đã nộp";
            case PENDING_KHOA_REVIEW -> "Chờ Khoa duyệt";
            case KHOA_APPROVED, PENDING_TRUONG_REVIEW -> "Chờ Trường duyệt";
            case KHOA_REJECTED -> "Khoa từ chối";
            case TRUONG_APPROVED -> "Chờ công nhận";
            case TRUONG_REJECTED -> "Trường từ chối";
            case FINAL_APPROVED -> "Đã công nhận";
        };
    }

    private static MarkerTemplateValidationException fail(String message) {
        return new MarkerTemplateValidationException(message);
    }
}
