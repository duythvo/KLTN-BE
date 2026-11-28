package fit.iuh.evaluation.template;

import fit.iuh.evaluation.entity.*;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.history.AchievementCode;
import fit.iuh.evaluation.history.AchievementRecord;
import fit.iuh.evaluation.history.AchievementRecordRepository;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.SchoolReviewService;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.service.form.marker.SystemSourceProvider;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * "Dữ liệu hệ thống" của biểu mẫu EES (danh mục: {@link EesDataCatalog}). Ngữ cảnh: đợt, đơn vị, người (userId hoặc phiếu
 * evaluationId), hồ sơ thi đua (dossierId); thiếu thì suy ra — người mặc định là người đang đăng nhập, đơn vị là đơn vị của
 * người đó, đợt là đợt của phiếu / hồ sơ.
 * Danh hiệu theo mốc: REGISTERED (cá nhân đăng ký) → UNIT (đơn vị đề nghị sau họp) → SCHOOL (HĐ trường thông qua + phiếu bầu
 * trường, chỉ Nhà trường xem trước khi có quyết định) → DECISION (kết quả chính thức ghi khi Hiệu trưởng ký quyết định).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EesSystemSourceProvider implements SystemSourceProvider {
    static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final Map<String, String> RATING = Map.of(
            "HOAN_THANH_XUAT_SAC_NHIEM_VU", "Hoàn thành xuất sắc nhiệm vụ", "HOAN_THANH_TOT_NHIEM_VU", "Hoàn thành tốt nhiệm vụ",
            "HOAN_THANH_NHIEM_VU", "Hoàn thành nhiệm vụ", "KHONG_HOAN_THANH_NHIEM_VU", "Không hoàn thành nhiệm vụ");
    static final Map<String, String> TITLE = Map.of(
            "TITLE_LDTT_CN", "Lao động tiên tiến", "TITLE_CSTDCS", "Chiến sĩ thi đua cơ sở",
            "TITLE_LDTT_TT", "Tập thể Lao động tiên tiến", "TITLE_LDXS_TT", "Tập thể Lao động xuất sắc");
    static final Map<AchievementCode, String> TITLE_OF_CODE = Map.of(
            AchievementCode.LAO_DONG_TIEN_TIEN, "TITLE_LDTT_CN", AchievementCode.CHIEN_SI_THI_DUA_CO_SO, "TITLE_CSTDCS",
            AchievementCode.TAP_THE_LAO_DONG_TIEN_TIEN, "TITLE_LDTT_TT", AchievementCode.TAP_THE_LAO_DONG_XUAT_SAC, "TITLE_LDXS_TT");
    static final Map<String, String> DISCIPLINE = Map.of("NONE", "Không", "REPRIMAND", "Khiển trách", "WARNING", "Cảnh cáo",
            "DEMOTION", "Cách chức / Giáng chức", "DISMISSAL", "Buộc thôi việc");

    private final EesDataCatalog catalog;
    private final EvaluationAccessPolicy access;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final EvaluationPeriodRepository periods;
    private final PersonalEvaluationRepository evaluations;
    private final EmulationDossierRepository dossiers;
    private final UnitEvaluationRepository unitEvaluations;
    private final EmulationDecisionRepository decisions;
    private final DisciplineRecordRepository disciplines;
    private final AchievementRecordRepository history;
    private final SchoolReviewService schoolReview;

    @Override
    public void validate(MarkerFieldSchema field) {
        catalog.validate(field);
    }

    /**
     * Chốt bộ hồ sơ (trong {@link fit.iuh.evaluation.archive.SnapshotMemo}): nạp một lượt dữ liệu theo người của cả khoa — tài khoản, phiếu (vào bộ nhớ của
     * transaction, findById sau đó không hỏi lại DB), kỷ luật, lịch sử thi đua. Cách tính từng biến không đổi.
     */
    public void preload(String periodId, String departmentId) {
        if (!fit.iuh.evaluation.archive.SnapshotMemo.active() || periodId == null || departmentId == null) return;
        List<String> ids = users.findByDepartment_Id(departmentId).stream().map(User::getId).toList();
        fit.iuh.evaluation.archive.SnapshotMemo.put(List.of("staff", departmentId), ids.size());
        if (ids.isEmpty()) return;
        evaluations.findByPeriodIdAndUserIdIn(periodId, ids);
        Map<String, List<DisciplineRecord>> disc = new HashMap<>();
        for (var d : disciplines.findByPeriodIdAndUserIdIn(periodId, ids)) disc.computeIfAbsent(d.getUserId(), k -> new ArrayList<>()).add(d);
        Map<String, List<AchievementRecord>> hist = new HashMap<>();
        for (var r : history.findByUserIdInOrderByAcademicYearDescCreatedAtAsc(ids)) hist.computeIfAbsent(r.getUserId(), k -> new ArrayList<>()).add(r);
        for (String id : ids) {
            fit.iuh.evaluation.archive.SnapshotMemo.put(List.of("discipline", periodId, id), disc.getOrDefault(id, List.of()));
            fit.iuh.evaluation.archive.SnapshotMemo.put(List.of("historyUser", id), hist.getOrDefault(id, List.of()));
        }
    }

    /** Ngữ cảnh đã suy ra cho một lần điền. */
    record Ctx(User actor, User subject, EvaluationPeriod period, PersonalEvaluation evaluation, String departmentId,
               EmulationDossier dossier, Map<String, String> issues) {}

    @Override
    public Result resolve(List<MarkerFieldSchema> fields, SourceContext context) {
        var ctx = context(context == null ? new SourceContext(null, null, null, null) : context);
        Map<String, Object> values = new LinkedHashMap<>();
        for (var field : fields) {
            var entry = catalog.entry(field.source().key()).orElse(null);
            if (entry == null || !entry.computed()) continue; // dữ liệu do trang của chức năng gửi
            try {
                values.put(field.name(), value(entry, field, ctx));
            } catch (Missing m) {
                values.put(field.name(), entry.list() ? List.of() : null);
                ctx.issues().put(field.name(), m.getMessage());
            }
        }
        var out = new SourceContext(null, null, ctx.departmentId(), null, ctx.period() == null ? null : ctx.period().getId(),
                ctx.subject().getId(), ctx.evaluation() == null ? null : ctx.evaluation().getId(), ctx.dossier() == null ? null : ctx.dossier().getId());
        return new Result(values, out, ctx.issues());
    }

    /** Dữ liệu chưa có (thiếu ngữ cảnh, chưa tới mốc…): trường để trống kèm lý do. */
    static final class Missing extends RuntimeException {
        Missing(String message) { super(message, null, false, false); }
    }

    Ctx context(SourceContext c) {
        User actor = access.currentUser();
        PersonalEvaluation evaluation = c.evaluationId() == null ? null
                : evaluations.findById(c.evaluationId()).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy phiếu đánh giá."));
        EmulationDossier dossier = c.dossierId() == null ? null
                : dossiers.findById(c.dossierId()).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
        String periodId = first(c.periodId(), evaluation == null ? null : evaluation.getPeriod().getId(), dossier == null ? null : dossier.getPeriod().getId());
        EvaluationPeriod period = periodId == null ? null : periods.findById(periodId).orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
        String subjectId = first(evaluation == null ? null : evaluation.getUserId(), c.userId());
        User subject = subjectId == null ? actor : users.findById(subjectId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (evaluation == null && period != null) evaluation = evaluations.findByPeriodIdAndUserId(period.getId(), subject.getId()).orElse(null);
        String departmentId = first(c.departmentId(), dossier == null ? null : dossier.getDepartmentId(), EvaluationAccessPolicy.departmentOf(subject));
        if (dossier == null && period != null && departmentId != null) {
            String pid = period.getId(), did = departmentId;
            dossier = fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("dossier", pid, did), () -> dossiers.findByPeriodIdAndDepartmentId(pid, did).orElse(null));
        }

        boolean wide = access.isSchool() || access.isCouncilMember();
        if (!Objects.equals(subject.getId(), actor.getId()) && !wide
                && !(evaluation != null ? access.canViewEvaluation(actor, evaluation, subject)
                    : access.has(EvaluationAccessPolicy.UNIT) && Objects.equals(EvaluationAccessPolicy.departmentOf(actor), EvaluationAccessPolicy.departmentOf(subject))))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không xem được dữ liệu của người này.");
        if (departmentId != null && !wide && !departmentId.equals(EvaluationAccessPolicy.departmentOf(actor)))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ lấy được dữ liệu của đơn vị mình.");
        return new Ctx(actor, subject, period, evaluation, departmentId, dossier, new LinkedHashMap<>());
    }

    Object value(EesDataCatalog.Entry entry, MarkerFieldSchema field, Ctx c) {
        Map<String, String> p = field.source().params() == null ? Map.of() : field.source().params();
        LocalDate today = LocalDate.now(VN);
        return switch (entry.key()) {
            case "academicYear" -> period(c).getAcademicYear();
            case "periodName" -> period(c).getName();
            case "today" -> DMY.format(today);
            case "todayDay" -> two(today.getDayOfMonth());
            case "todayMonth" -> two(today.getMonthValue());
            case "todayYear" -> String.valueOf(today.getYear());
            case "guidanceNumber" -> period(c).getGuidanceDocNumber();
            case "guidanceDate", "guidanceDay", "guidanceMonth", "guidanceYear" -> datePart(entry.key().substring(8), period(c).getGuidanceDocDate());
            case "fullName" -> c.subject().getFullName();
            case "personalId" -> c.subject().getPersonalId();
            case "email" -> c.subject().getEmail();
            case "phoneNumber" -> c.subject().getPhoneNumber();
            case "departmentName" -> c.subject().getDepartment() == null ? null : c.subject().getDepartment().getDepartmentName();
            case "hireDate" -> c.subject().getHireDate() == null ? null : DMY.format(c.subject().getHireDate());
            case "userSignature" -> c.subject().getSignatureUrl();
            case "unitName" -> department(c).getDepartmentName();
            case "unitLeaderFullName" -> leader(c).map(User::getFullName).orElse(null);
            case "unitLeaderStoredSignature" -> leader(c).map(User::getSignatureUrl).orElse(null);
            case "unitStaffCount" -> String.valueOf(fit.iuh.evaluation.archive.SnapshotMemo.<Integer>get(List.of("staff", department(c).getId()),
                    () -> users.findByDepartment_Id(department(c).getId()).size()));
            case "selfRating" -> rating(evaluation(c).getSelfRating());
            case "unitRating" -> rating(evaluation(c).getUnitRating());
            case "schoolRatingText" -> rating(evaluation(c).getSchoolRating());
            case "finalRating" -> finalRating(evaluation(c));
            case "unitAppraisalRating" -> rating(fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("unitAppraisal", period(c).getId(), department(c).getId()),
                    () -> unitEvaluations.findByPeriodIdAndDepartmentId(period(c).getId(), department(c).getId())
                    .map(UnitEvaluation::getAppraisalRating).orElse(null)));
            case "disciplineLevel" -> DISCIPLINE.get(fit.iuh.evaluation.archive.SnapshotMemo.<List<DisciplineRecord>>get(List.of("discipline", period(c).getId(), c.subject().getId()),
                            () -> disciplines.findByPeriodIdAndUserIdIn(period(c).getId(), List.of(c.subject().getId()))).stream()
                    .map(DisciplineRecord::getDisciplineLevel).filter(Objects::nonNull).max(Comparator.comparingInt(d -> d.getLevel()))
                    .map(Enum::name).orElse("NONE"));
            case "awardCount" -> String.valueOf(awardeesOnce(c, p).size());
            case "awardList" -> rows(awardeesOnce(c, p).stream().map(a -> {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("fullName", a.fullName()); r.put("personalId", a.personalId()); r.put("departmentName", a.departmentName());
                r.put("title", String.join(", ", a.titles().stream().map(TITLE::get).toList())); r.put("finalRating", a.finalRating());
                return r;
            }).toList(), field);
            case "collectiveTitle" -> collectivesOnce(c, p.get("stage"), true).stream().findFirst().map(r -> (String) r.get("title")).orElse(null);
            case "collectiveList" -> rows(collectivesOnce(c, p.get("stage"), false), field);
            case "decisionNumber" -> decision(c).getDecisionNumber();
            case "decisionDate" -> decision(c).getSignDate() == null ? null : DMY.format(decision(c).getSignDate().toInstant().atZone(VN));
            case "decisionSignerName" -> decision(c).getSignerName();
            case "decisionSignerTitle" -> decision(c).getSignerTitle();
            case "decisionSummary" -> decision(c).getSummary();
            case "history" -> rows(history(c, p.get("subject"), p.get("kind")).stream().map(r -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("year", r.getAcademicYear()); m.put("content", r.getContent()); m.put("decision", decisionText(r));
                return m;
            }).toList(), field);
            case "prevRating", "prevRatingDecision" -> {
                String previous = previousYear(period(c).getAcademicYear());
                var row = history(c, "PERSON", "RATING").stream().filter(r -> previous.equals(r.getAcademicYear())).findFirst()
                        .orElseThrow(() -> new Missing("Chưa có xếp loại năm học " + previous + " đã xác thực."));
                yield "prevRating".equals(entry.key()) ? row.getContent() : decisionText(row);
            }
            case "signStepName", "signStepDate" -> throw new Missing("Điền khi người ký ký văn bản.");
            default -> throw new Missing("Hệ thống chưa tính được “" + entry.label() + "”.");
        };
    }

    // ------------------------------------------------------------------ ngữ cảnh

    private static EvaluationPeriod period(Ctx c) {
        if (c.period() == null) throw new Missing("Chọn đợt đánh giá.");
        return c.period();
    }

    private static PersonalEvaluation evaluation(Ctx c) {
        period(c);
        if (c.evaluation() == null) throw new Missing(c.subject().getFullName() + " chưa có phiếu đánh giá trong đợt này.");
        return c.evaluation();
    }

    private Department department(Ctx c) {
        if (c.departmentId() == null) throw new Missing("Chọn đơn vị.");
        return departments.findById(c.departmentId()).orElseThrow(() -> new Missing("Không tìm thấy đơn vị."));
    }

    private Optional<User> leader(Ctx c) {
        var head = department(c).getHeadUserId();
        return head == null ? Optional.empty() : users.findById(head);
    }

    private EmulationDecision decision(Ctx c) {
        String pid = period(c).getId();
        EmulationDecision d = fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("decision", pid), () -> decisions.findByPeriodId(pid).orElse(null));
        if (d == null) throw new Missing("Đợt chưa có quyết định khen thưởng.");
        return d;
    }

    // lần chốt bộ hồ sơ: danh sách chung của khoa / trường chỉ tính một lần (cùng người chốt, cùng đợt)
    private List<Awardee> awardeesOnce(Ctx c, Map<String, String> p) {
        return fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("awardees", period(c).getId(), Objects.toString(c.departmentId(), ""), new TreeMap<>(p)), () -> awardees(c, p));
    }

    private List<Map<String, Object>> collectivesOnce(Ctx c, String stage, boolean one) {
        return fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("collectives", period(c).getId(), Objects.toString(c.departmentId(), ""), Objects.toString(stage, ""), one),
                () -> collectives(c, stage, one));
    }

    // ------------------------------------------------------------------ danh hiệu theo mốc

    record Awardee(String userId, String fullName, String personalId, String departmentId, String departmentName, Set<String> titles, String finalRating) {}

    List<Awardee> awardees(Ctx c, Map<String, String> p) {
        String stage = p.getOrDefault("stage", "DECISION"), title = p.getOrDefault("title", "ALL");
        boolean school = "SCHOOL".equals(p.get("scope"));
        String departmentId = school ? null : department(c).getId();
        if (school && !"DECISION".equals(stage) && !(access.isSchool() || access.isCouncilMember()))
            throw new Missing("Danh sách toàn trường chỉ xem được sau khi có quyết định.");
        String year = period(c).getAcademicYear();
        Map<String, String> deptNames = new HashMap<>();
        List<Awardee> out = new ArrayList<>();
        switch (stage) {
            case "REGISTERED" -> {
                for (var e : evaluations.findByPeriodId(c.period().getId())) {
                    var u = users.findById(e.getUserId()).orElse(null);
                    if (u == null || departmentId != null && !departmentId.equals(EvaluationAccessPolicy.departmentOf(u))) continue;
                    out.add(awardee(u, registered(e.getRegisteredTitlesJson()), finalRating(e), deptNames));
                }
            }
            case "UNIT" -> {
                var list = departmentId == null ? dossiers.findByPeriodId(c.period().getId())
                        : dossiers.findByPeriodIdAndDepartmentId(c.period().getId(), departmentId).map(List::of).orElse(List.of());
                if (list.isEmpty()) throw new Missing("Đơn vị chưa lập hồ sơ thi đua (chưa họp bình xét).");
                Map<String, Set<String>> titles = new LinkedHashMap<>();
                for (var d : list) for (var n : d.getNominations())
                    if (Boolean.TRUE.equals(n.getIsRecommended()) && n.getUserId() != null)
                        titles.computeIfAbsent(n.getUserId(), k -> new LinkedHashSet<>()).add(normalize(n.getAwardTitle()));
                titles.forEach((userId, t) -> users.findById(userId).ifPresent(u -> out.add(awardee(u, t,
                        evaluations.findByPeriodIdAndUserId(c.period().getId(), userId).map(EesSystemSourceProvider::finalRating).orElse(null), deptNames))));
            }
            case "SCHOOL" -> {
                if (!decisions.existsByPeriodId(c.period().getId())) {
                    if (!(access.isSchool() || access.isCouncilMember()))
                        throw new Missing("Kết quả Hội đồng trường chỉ công bố khi có quyết định.");
                    @SuppressWarnings("unchecked")
                    var people = (List<Map<String, Object>>) schoolReview.finalList(c.period().getId()).get("people");
                    for (var r : people) {
                        if (departmentId != null && !departmentId.equals(r.get("departmentId"))) continue;
                        Set<String> t = new LinkedHashSet<>();
                        if (Boolean.TRUE.equals(r.get("isLdtt"))) t.add("TITLE_LDTT_CN");
                        if (Boolean.TRUE.equals(r.get("isCstdcs"))) t.add("TITLE_CSTDCS");
                        out.add(new Awardee((String) r.get("userId"), (String) r.get("fullName"), (String) r.get("personalId"),
                                (String) r.get("departmentId"), (String) r.get("departmentName"), t, rating(r.get("finalRating"))));
                    }
                } else out.addAll(decided(c, departmentId, year, deptNames));
            }
            default -> {
                if (!decisions.existsByPeriodId(c.period().getId())) throw new Missing("Đợt chưa có quyết định khen thưởng.");
                out.addAll(decided(c, departmentId, year, deptNames));
            }
        }
        return out.stream().filter(a -> "ALL".equals(title) ? !a.titles().isEmpty() : a.titles().contains(title))
                .map(a -> "ALL".equals(title) ? a : new Awardee(a.userId(), a.fullName(), a.personalId(), a.departmentId(), a.departmentName(), Set.of(title), a.finalRating()))
                .sorted(Comparator.comparing((Awardee a) -> Objects.toString(a.departmentName(), "")).thenComparing(a -> Objects.toString(a.fullName(), "")))
                .toList();
    }

    /** Kết quả chính thức: dòng lịch sử hệ thống ghi khi Hiệu trưởng ký quyết định. */
    private List<Awardee> decided(Ctx c, String departmentId, String year, Map<String, String> deptNames) {
        var number = decision(c).getDecisionNumber();
        Map<String, Set<String>> titles = new LinkedHashMap<>();
        Map<String, String> ratings = new HashMap<>();
        for (var r : history.findByAcademicYearAndSourceAndDecisionNumber(year, AchievementRecord.Source.SYSTEM, number)) {
            if (r.getSubjectType() != AchievementRecord.SubjectType.PERSON || r.getUserId() == null) continue;
            if (TITLE_OF_CODE.containsKey(r.getCode())) titles.computeIfAbsent(r.getUserId(), k -> new LinkedHashSet<>()).add(TITLE_OF_CODE.get(r.getCode()));
            else if (r.getKind() == AchievementRecord.Kind.RATING) ratings.put(r.getUserId(), r.getContent());
        }
        List<Awardee> out = new ArrayList<>();
        titles.forEach((userId, t) -> users.findById(userId).ifPresent(u -> {
            if (departmentId == null || departmentId.equals(EvaluationAccessPolicy.departmentOf(u))) out.add(awardee(u, t, ratings.get(userId), deptNames));
        }));
        return out;
    }

    private static Awardee awardee(User u, Set<String> titles, String finalRating, Map<String, String> deptNames) {
        String deptId = EvaluationAccessPolicy.departmentOf(u);
        String deptName = deptId == null ? null : deptNames.computeIfAbsent(deptId, k -> u.getDepartment().getDepartmentName());
        return new Awardee(u.getId(), u.getFullName(), u.getPersonalId(), deptId, deptName, titles, finalRating);
    }

    /** Danh hiệu tập thể theo mốc: đơn vị của văn bản (one) hoặc mọi đơn vị. */
    private List<Map<String, Object>> collectives(Ctx c, String stage, boolean one) {
        String departmentId = one ? department(c).getId() : null;
        List<Map<String, Object>> out = new ArrayList<>();
        switch (stage == null ? "DECISION" : stage) {
            case "UNIT" -> {
                var list = one ? dossiers.findByPeriodIdAndDepartmentId(period(c).getId(), departmentId).map(List::of).orElse(List.of())
                        : dossiers.findByPeriodId(period(c).getId());
                for (var d : list) if (TITLE.containsKey(d.getUnitTitleProposed())) out.add(collective(d.getDepartmentId(), d.getUnitTitleProposed()));
            }
            case "SCHOOL" -> {
                if (!decisions.existsByPeriodId(period(c).getId())) {
                    if (!(access.isSchool() || access.isCouncilMember()))
                        throw new Missing("Kết quả Hội đồng trường chỉ công bố khi có quyết định.");
                    @SuppressWarnings("unchecked")
                    var list = (List<Map<String, Object>>) schoolReview.finalList(period(c).getId()).get("collectives");
                    for (var r : list) if (TITLE.containsKey(String.valueOf(r.get("title"))) && (departmentId == null || departmentId.equals(r.get("departmentId"))))
                        out.add(collective((String) r.get("departmentId"), (String) r.get("title")));
                } else return collectives(c, "DECISION", one);
            }
            default -> {
                var number = decision(c).getDecisionNumber();
                for (var r : history.findByAcademicYearAndSourceAndDecisionNumber(period(c).getAcademicYear(), AchievementRecord.Source.SYSTEM, number))
                    if (r.getSubjectType() == AchievementRecord.SubjectType.UNIT && TITLE_OF_CODE.containsKey(r.getCode())
                            && (departmentId == null || departmentId.equals(r.getDepartmentId())))
                        out.add(collective(r.getDepartmentId(), TITLE_OF_CODE.get(r.getCode())));
            }
        }
        out.sort(Comparator.comparing(r -> Objects.toString(r.get("departmentName"), "")));
        return out;
    }

    private Map<String, Object> collective(String departmentId, String title) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("departmentName", departments.findById(departmentId).map(Department::getDepartmentName).orElse(departmentId));
        r.put("title", TITLE.get(title));
        return r;
    }

    // ------------------------------------------------------------------ lịch sử

    private List<AchievementRecord> history(Ctx c, String subject, String kind) {
        var rows = "UNIT".equals(subject)
                ? fit.iuh.evaluation.archive.SnapshotMemo.<List<AchievementRecord>>get(List.of("historyUnit", department(c).getId()),
                    () -> history.findBySubjectTypeAndDepartmentIdOrderByAcademicYearDescCreatedAtAsc(AchievementRecord.SubjectType.UNIT, department(c).getId()))
                : fit.iuh.evaluation.archive.SnapshotMemo.<List<AchievementRecord>>get(List.of("historyUser", c.subject().getId()),
                    () -> history.findByUserIdOrderByAcademicYearDescCreatedAtAsc(c.subject().getId())).stream()
                    .filter(r -> r.getSubjectType() == AchievementRecord.SubjectType.PERSON).toList();
        return rows.stream().filter(r -> r.getStatus() == AchievementRecord.Status.VERIFIED && r.getKind() != null && r.getKind().name().equals(kind)).toList();
    }

    static String decisionText(AchievementRecord r) {
        StringBuilder out = new StringBuilder();
        if (r.getDecisionNumber() != null && !r.getDecisionNumber().isBlank()) out.append("Số ").append(r.getDecisionNumber());
        if (r.getDecisionDate() != null) out.append(out.isEmpty() ? "" : ", ").append("ngày ").append(DMY.format(r.getDecisionDate()));
        if (r.getIssuingAuthority() != null && !r.getIssuingAuthority().isBlank()) out.append(out.isEmpty() ? "" : " của ").append(r.getIssuingAuthority());
        return out.toString();
    }

    // ------------------------------------------------------------------ định dạng

    /** Dòng của bảng: STT + đúng các cột mà bảng của mẫu lấy (mỗi cột chọn một cột của danh sách). */
    static List<Map<String, Object>> rows(List<Map<String, Object>> data, MarkerFieldSchema field) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            Map<String, Object> source = new LinkedHashMap<>(data.get(i));
            source.put("stt", String.valueOf(i + 1));
            Map<String, Object> row = new LinkedHashMap<>();
            if (field.columns() == null) row.putAll(source);
            else for (var column : field.columns()) row.put(column.name(), source.get(column.source().key()));
            out.add(row);
        }
        return out;
    }

    static String finalRating(PersonalEvaluation e) {
        return rating(e.getSchoolRating() != null ? e.getSchoolRating() : e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating());
    }

    static String rating(Object r) {
        return r == null ? null : RATING.getOrDefault(r instanceof AnnualEvaluationRating a ? a.name() : String.valueOf(r), String.valueOf(r));
    }

    static String normalize(String title) {
        return title == null ? "" : title.trim().toUpperCase().replace('Đ', 'D');
    }

    static Set<String> registered(String json) {
        Set<String> out = new LinkedHashSet<>();
        if (json == null) return out;
        var m = java.util.regex.Pattern.compile("\"([A-Z_]+)\"").matcher(json);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    static String previousYear(String academicYear) {
        var m = java.util.regex.Pattern.compile("^(\\d{4})-(\\d{4})$").matcher(academicYear == null ? "" : academicYear);
        if (!m.find()) throw new Missing("Năm học của đợt không đúng dạng 2024-2025.");
        return (Integer.parseInt(m.group(1)) - 1) + "-" + (Integer.parseInt(m.group(2)) - 1);
    }

    private static String datePart(String part, Date date) {
        if (date == null) return null;
        var d = date.toInstant().atZone(VN).toLocalDate();
        return switch (part) {
            case "Day" -> two(d.getDayOfMonth());
            case "Month" -> two(d.getMonthValue());
            case "Year" -> String.valueOf(d.getYear());
            default -> DMY.format(d);
        };
    }

    private static String two(int n) { return n < 10 ? "0" + n : String.valueOf(n); }

    @SafeVarargs
    private static <T> T first(T... values) {
        for (T v : values) if (v != null && !(v instanceof String s && s.isBlank())) return v;
        return null;
    }
}
