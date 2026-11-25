package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDecisionRepository;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.evaluation.voting.repository.VoteSessionRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * PHASE-15 ① — Nhà trường thẩm định hồ sơ một khoa: xem từng cá nhân (Mẫu 01/02, Mẫu 6), tự kiểm tra tiêu chuẩn,
 * nhóm CSTĐCS (A: trong suất 15% khoa đề nghị; B: đạt > 50% nhưng trượt suất), đánh giá mục IV Mẫu 01/02.
 */
@Service
@RequiredArgsConstructor
public class SchoolReviewService {

    private static final BigDecimal HALF = BigDecimal.valueOf(50);

    /**
     * TẠM (2026-11-24, theo yêu cầu chủ dự án): cấp Trường chỉ Duyệt / Không duyệt (trả về) từng hồ sơ rồi TC-HC ban hành.
     * Giữ nguyên kết quả đơn vị; bỏ thẩm định chi tiết, Hội đồng trường bầu CSTĐCS, trần 20%, chữ ký Chủ tịch. Bật lại đủ bước: false.
     */
    public static final boolean SIMPLE_SCHOOL = true;

    /**
     * deploy_v6 (2026-11-25): không còn cấp Trường. Khoa ký nộp bộ hồ sơ = hoàn tất (hồ sơ "Đơn vị đã duyệt", ghi lịch sử
     * thi đua); hết hạn giai đoạn bình xét thì đợt tự kết thúc. Bật lại cấp Trường: false (đồng bộ FE schoolMode.NO_SCHOOL).
     */
    public static final boolean NO_SCHOOL = true;

    private final EmulationDossierRepository dossierRepository;
    private final EmulationDecisionRepository decisionRepository;
    private final PersonalEvaluationRepository evaluationRepository;
    private final UserRepository userRepository;
    private final VoteSessionRepository sessionRepository;
    private final VoteCandidateRepository candidateRepository;
    private final EvaluationEligibilityService eligibilityService;
    private final EvaluationAccessPolicy access;
    private final fit.iuh.evaluation.repository.UnitEvaluationRepository unitEvaluationRepository;
    private final fit.iuh.shared.repository.department.DepartmentRepository departmentRepository;
    private final CouncilAppraisalService appraisalService;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final fit.iuh.evaluation.repository.EvaluationPeriodRepository periodRepository;
    private final fit.iuh.evaluation.history.AchievementRecordRepository historyRepository;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private fit.iuh.evaluation.voting.service.VotingService votingService;
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    private static final Set<String> II2_LEVELS = Set.of("2.1", "2.2", "2.3", "2.4", "2.5");
    private static final Set<String> TITLES = Set.of("NONE", "TITLE_LDTT_TT", "TITLE_LDXS_TT");

    public record CollectiveRequest(String dossierId, String schoolCriteriaJson, AnnualEvaluationRating rating, String ratingNote,
                                    String title, String titleNote) {}

    public record ApplyRequest(String dossierId, List<String> evaluationIds, String comment, AnnualEvaluationRating rating, String ratingNote) {}

    private EmulationDossier dossier(String dossierId) {
        if (!access.isSchool() && !access.has(EvaluationAccessPolicy.COUNCIL))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Nhà trường (TC-HC, Hội đồng) thẩm định hồ sơ đơn vị.");
        return dossierRepository.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.EMULATION_DOSSIER_NOT_FOUND));
    }

    /** Sửa được khi hồ sơ đang chờ thẩm định và đợt chưa ban hành quyết định. */
    private boolean editable(EmulationDossier d) {
        return (d.getStatus() == EmulationDossierStatus.SUBMITTED || d.getStatus() == EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION)
                && !decisionRepository.existsByPeriodId(d.getPeriod().getId());
    }

    /** Mọi cán bộ được đánh giá của khoa có hồ sơ đã duyệt vào bình xét (kể cả trưởng đơn vị — mục IV do trường ghi cho mọi người). */
    private List<PersonalEvaluation> people(EmulationDossier d) {
        List<String> ids = userRepository.findByDepartment_Id(d.getDepartmentId()).stream().filter(User::isEvaluatedStaff).map(User::getId).toList();
        if (ids.isEmpty()) return List.of();
        return evaluationRepository.findByPeriodIdAndUserIdIn(d.getPeriod().getId(), ids).stream()
                .filter(e -> e.getStatus() != null && e.getStatus().isApprovedForEmulation()).toList();
    }

    /**
     * Tiến độ thẩm định một đơn vị (trang cấp trường): status null = chưa nộp; people = cá nhân trong hồ sơ, withComment = đã có mục IV,
     * groupA / groupAReviewed = CSTĐCS khoa đề nghị / đã xem hồ sơ; collectiveDone = đã chấm Mẫu 07, xếp loại đơn vị và chốt danh hiệu tập thể.
     */
    public record UnitProgress(String departmentId, String departmentName, String dossierId, String status,
                               int people, int withComment, int groupA, int groupAReviewed, boolean collectiveDone) {}

    /** Mọi đơn vị phải nộp hồ sơ (có cán bộ thuộc diện đánh giá hoặc đã có hồ sơ), kể cả đơn vị chưa nộp. */
    @Transactional(readOnly = true)
    public List<UnitProgress> progress(String periodId) {
        if (!access.isSchool() && !access.has(EvaluationAccessPolicy.COUNCIL))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Nhà trường (TC-HC, Hội đồng) xem tiến độ thẩm định.");
        Map<String, EmulationDossier> byDept = new HashMap<>();
        dossierRepository.findByPeriodId(periodId).forEach(d -> byDept.putIfAbsent(d.getDepartmentId(), d));
        Set<String> depts = new HashSet<>(byDept.keySet());
        userRepository.findAll().stream().filter(User::isEvaluatedStaff).map(EvaluationAccessPolicy::departmentOf)
                .filter(Objects::nonNull).forEach(depts::add);
        Map<String, String> names = new HashMap<>();
        departmentRepository.findAllById(depts).forEach(x -> names.put(x.getId(), x.getDepartmentName()));
        List<UnitProgress> out = new ArrayList<>();
        for (String id : depts) {
            EmulationDossier d = byDept.get(id);
            String name = names.getOrDefault(id, id);
            if (d == null || d.getStatus() == EmulationDossierStatus.DRAFT) {
                out.add(new UnitProgress(id, name, d == null ? null : d.getId(), null, 0, 0, 0, 0, false));
                continue;
            }
            List<PersonalEvaluation> list = people(d);
            List<PersonalEvaluation> a = list.stream().filter(e -> recommended(d, e.getUserId(), "CSTDCS")).toList();
            var u = unitEvaluationRepository.findByPeriodIdAndDepartmentId(periodId, id).orElse(null);
            out.add(new UnitProgress(id, name, d.getId(), d.getStatus().name(), list.size(),
                    (int) list.stream().filter(e -> e.getSchoolComment() != null && !e.getSchoolComment().isBlank()).count(),
                    a.size(), (int) a.stream().filter(e -> Boolean.TRUE.equals(e.getSchoolReviewed())).count(),
                    u != null && u.getSchoolCriteriaJson() != null && u.getAppraisalRating() != null && d.getSchoolCollectiveTitle() != null));
        }
        out.sort(Comparator.comparing(UnitProgress::departmentName, Comparator.nullsLast(Comparator.naturalOrder())));
        return out;
    }

    private static AnnualEvaluationRating unitRating(PersonalEvaluation e) {
        return e.getUnitRating() != null ? e.getUnitRating() : e.getSelfRating();
    }

    private static boolean recommended(EmulationDossier d, String userId, String code) {
        return d.getNominations().stream().anyMatch(n -> Boolean.TRUE.equals(n.getIsRecommended()) && userId.equals(n.getUserId())
                && n.getAwardTitle() != null && n.getAwardTitle().contains(code));
    }

    /** Nhóm B: vòng bầu CSTĐCS của khoa (đã áp kết quả bầu lại) — đạt > 50% nhưng không trúng suất. evaluationId → tỷ lệ %. */
    public Map<String, BigDecimal> groupB(String periodId, String departmentId) {
        Map<String, BigDecimal> out = new HashMap<>();
        sessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(periodId, departmentId, VoteSessionKind.UNIT_CSTDCS)
                .filter(s -> s.getStatus() == VoteSessionStatus.CLOSED || s.getStatus() == VoteSessionStatus.PUBLISHED)
                .ifPresent(s -> candidateRepository.findBySessionIdOrderByOrderIndexAsc(s.getId()).forEach(c -> {
                    if (c.getEvaluationId() != null && !Boolean.TRUE.equals(c.getIsPassed())
                            && c.getVoteRatio() != null && c.getVoteRatio().compareTo(HALF) > 0)
                        out.put(c.getEvaluationId(), c.getVoteRatio());
                }));
        return out;
    }

    private static Map<String, Object> check(EligibilityResult r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eligible", r != null && r.eligible());
        m.put("reasons", r == null ? List.of("Chưa có dữ liệu") : r.eligible() ? List.of() : !r.failedReasons().isEmpty() ? r.failedReasons() : r.pendingReasons());
        return m;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(String dossierId) {
        EmulationDossier d = dossier(dossierId);
        List<PersonalEvaluation> list = people(d);
        Map<String, User> users = new HashMap<>();
        userRepository.findAllById(list.stream().map(PersonalEvaluation::getUserId).toList()).forEach(u -> users.put(u.getId(), u));
        Map<String, AnnualEvaluationRating> ratingByUser = new LinkedHashMap<>();
        list.forEach(e -> ratingByUser.put(e.getUserId(), unitRating(e)));
        Map<String, PersonalEligibilitySummaryDto> elig = eligibilityService.evaluatePersonalEligibilityMany(d.getPeriod().getId(), ratingByUser);
        Map<String, BigDecimal> b = groupB(d.getPeriod().getId(), d.getDepartmentId());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (PersonalEvaluation e : list) {
            User u = users.get(e.getUserId());
            var s = elig.get(e.getUserId());
            boolean a = recommended(d, e.getUserId(), "CSTDCS");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("evaluationId", e.getId());
            row.put("userId", e.getUserId());
            row.put("fullName", u == null ? e.getUserId() : u.getFullName());
            row.put("personalId", u == null ? "" : u.getPersonalId());
            row.put("formType", e.getFormType());
            row.put("unitRating", unitRating(e));
            row.put("ldtt", recommended(d, e.getUserId(), "LDTT") || a);
            row.put("cstdcsGroup", a ? "A" : b.containsKey(e.getId()) ? "B" : null);
            row.put("unitVoteRatio", b.get(e.getId()));
            row.put("hasMau06", e.getCstdcsReportJson() != null && !e.getCstdcsReportJson().isBlank());
            row.put("ldttCheck", check(s == null ? null : s.getLdttResult()));
            row.put("cstdcsCheck", check(s == null ? null : s.getCstdcsResult()));
            row.put("schoolRating", e.getSchoolRating());
            row.put("schoolComment", e.getSchoolComment());
            row.put("schoolRatingNote", e.getSchoolRatingNote());
            row.put("schoolReviewed", Boolean.TRUE.equals(e.getSchoolReviewed()));
            rows.add(row);
        }
        rows.sort(Comparator.comparing(r -> String.valueOf(r.get("fullName"))));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dossierId", d.getId());
        out.put("periodId", d.getPeriod().getId());
        out.put("departmentId", d.getDepartmentId());
        out.put("status", d.getStatus());
        out.put("editable", editable(d));
        out.put("rows", rows);
        return out;
    }

    /** Mục IV hàng loạt: comment / rating null = giữ nguyên. Xếp loại khác mức đơn vị chốt → bắt buộc lý do. */
    @Transactional
    public Map<String, Object> apply(ApplyRequest r) {
        EmulationDossier d = dossier(r.dossierId());
        if (!editable(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không ở trạng thái chờ thẩm định — không sửa được.");
        if (r.evaluationIds() == null || r.evaluationIds().isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn ít nhất một người.");
        String comment = r.comment() == null ? null : r.comment().trim();
        if (comment != null && comment.length() > 2000) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhận xét tối đa 2000 ký tự.");
        if (comment == null && r.rating() == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập nhận xét hoặc chọn xếp loại.");
        String note = r.ratingNote() == null ? "" : r.ratingNote().trim();
        Map<String, PersonalEvaluation> allowed = new HashMap<>();
        people(d).forEach(e -> allowed.put(e.getId(), e));
        List<PersonalEvaluation> targets = new ArrayList<>();
        for (String id : new LinkedHashSet<>(r.evaluationIds())) {
            PersonalEvaluation e = allowed.get(id);
            if (e == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Có hồ sơ không thuộc đơn vị này.");
            if (comment != null) e.setSchoolComment(comment.isEmpty() ? null : comment);
            if (r.rating() != null) {
                boolean differs = r.rating() != unitRating(e);
                if (differs && note.isEmpty())
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Xếp loại khác mức đơn vị chốt — nhập lý do.");
                e.setSchoolRating(r.rating());
                e.setSchoolRatingNote(differs ? note : null);
            }
            targets.add(e);
        }
        evaluationRepository.saveAll(targets);
        return get(d.getId());
    }

    @Transactional
    public Map<String, Object> markReviewed(String dossierId, String evaluationId, boolean reviewed) {
        EmulationDossier d = dossier(dossierId);
        if (!editable(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không ở trạng thái chờ thẩm định.");
        PersonalEvaluation e = people(d).stream().filter(x -> x.getId().equals(evaluationId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không thuộc đơn vị này."));
        e.setSchoolReviewed(reviewed);
        evaluationRepository.save(e);
        return get(dossierId);
    }

    // ── ② Hội đồng trường: ứng viên nhóm B và số suất ──

    public record PoolCandidate(String evaluationId, String userId, String fullName, String personalId,
                                String departmentId, String departmentName, BigDecimal unitVoteRatio) {}

    /** ldtt: LĐTT được công nhận toàn trường; ceiling = floor(20% × ldtt); groupA: CSTĐCS khoa đề nghị; slots = ceiling − groupA. */
    public record Pool(boolean ready, List<String> pending, int ldtt, int ceiling, int groupA, int slots, List<PoolCandidate> candidates) {}

    /** Tính trên các hồ sơ đã Thông qua; ready = không còn hồ sơ đang chờ thẩm định. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Pool pool(String periodId) {
        List<String> pending = new ArrayList<>();
        int ldtt = 0, a = 0;
        List<PoolCandidate> candidates = new ArrayList<>();
        for (EmulationDossier d : dossierRepository.findByPeriodId(periodId)) {
            String deptName = departmentRepository.findById(d.getDepartmentId()).map(fit.iuh.shared.entity.Department::getDepartmentName).orElse(d.getDepartmentId());
            if (d.getStatus() == EmulationDossierStatus.SUBMITTED || d.getStatus() == EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION) {
                pending.add(deptName);
                continue;
            }
            if (d.getStatus() != EmulationDossierStatus.COUNCIL_APPROVED) continue;
            for (var r : (List<Map<String, Object>>) get(d.getId()).get("rows")) {
                if (Boolean.TRUE.equals(r.get("ldtt"))) ldtt++;
                if ("A".equals(r.get("cstdcsGroup"))) a++;
                if ("B".equals(r.get("cstdcsGroup")) && Boolean.TRUE.equals(r.get("hasMau06")))
                    candidates.add(new PoolCandidate((String) r.get("evaluationId"), (String) r.get("userId"), (String) r.get("fullName"),
                            (String) r.get("personalId"), d.getDepartmentId(), deptName, (BigDecimal) r.get("unitVoteRatio")));
            }
        }
        int ceiling = ldtt * 20 / 100; // CV 882 tr.6: CSTĐCS toàn trường không vượt quá 20% (làm tròn xuống)
        candidates.sort(Comparator.comparing(PoolCandidate::departmentName).thenComparing(PoolCandidate::fullName));
        return new Pool(pending.isEmpty(), pending, ldtt, ceiling, a, Math.max(0, ceiling - a), candidates);
    }

    // ── ①b Tập thể: Mẫu 07 (cột Ban Giám hiệu + ghi chú), xếp loại đơn vị, danh hiệu tập thể ──

    private fit.iuh.evaluation.entity.UnitEvaluation unit(EmulationDossier d) {
        return unitEvaluationRepository.findByPeriodIdAndDepartmentId(d.getPeriod().getId(), d.getDepartmentId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Đơn vị chưa có phiếu đánh giá đơn vị (Mẫu 07)."));
    }

    private static String title(EmulationDossier d) {
        return d.getUnitTitleProposed() == null || d.getUnitTitleProposed().isBlank() ? "NONE" : d.getUnitTitleProposed();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCollective(String dossierId) {
        EmulationDossier d = dossier(dossierId);
        var u = unit(d);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("editable", editable(d));
        out.put("unitCriteriaJson", u.getCriteriaScoresJson());
        out.put("proposedRating", u.getProposedRating());
        out.put("ratingCap", Boolean.TRUE.equals(u.getIsRatingCapped()) ? u.getRatingCap() : null);
        out.put("capReason", u.getCapReason());
        out.put("schoolCriteriaJson", u.getSchoolCriteriaJson());
        out.put("schoolRating", u.getAppraisalRating());
        out.put("schoolRatingNote", u.getAppraisalComment());
        out.put("unitTitleProposed", title(d));
        out.put("schoolTitle", d.getSchoolCollectiveTitle());
        out.put("schoolTitleNote", d.getSchoolCollectiveNote());
        out.put("collectiveReportJson", d.getCollectiveReportJson());
        return out;
    }

    /** Điểm Nhà trường: i1..i5 số nguyên 0–20, ii2Level hợp lệ, ii3Count 0–5. Trả tổng tiêu chí I. */
    static double validSchoolCriteria(String json) {
        com.fasterxml.jackson.databind.JsonNode o;
        try {
            o = JSON.readTree(json == null ? "{}" : json);
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Điểm Nhà trường chưa hợp lệ.");
        }
        double total = 0;
        for (int k = 1; k <= 5; k++) {
            var v = o.get("i" + k);
            if (v == null || !v.isIntegralNumber() || v.asInt() < 0 || v.asInt() > 20)
                throw new AppException(ErrorCode.INVALID_REQUEST, "Điểm Nhà trường tiêu chí I." + k + " phải từ 0 đến 20.");
            total += v.asInt();
        }
        if (o.get("ii2Level") == null || !II2_LEVELS.contains(o.get("ii2Level").asText()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mức tiêu chí II.2 của Nhà trường.");
        var ii3 = o.get("ii3Count");
        if (ii3 == null || !ii3.isIntegralNumber() || ii3.asInt() < 0 || ii3.asInt() > 5)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Tiêu chí II.3 của Nhà trường phải từ 0 đến 5 nhiệm vụ.");
        return total;
    }

    @Transactional
    public Map<String, Object> saveCollective(CollectiveRequest r) {
        EmulationDossier d = dossier(r.dossierId());
        if (!editable(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không ở trạng thái chờ thẩm định — không sửa được.");
        var u = unit(d);
        double totalI = validSchoolCriteria(r.schoolCriteriaJson());
        if (r.rating() == null) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn kết quả xếp loại của Nhà trường.");
        String ratingNote = r.ratingNote() == null ? "" : r.ratingNote().trim();
        if (r.rating() != u.getProposedRating() && ratingNote.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Xếp loại khác mức đơn vị tự đánh giá — nhập lý do.");
        String t = r.title() == null ? "" : r.title();
        if (!TITLES.contains(t)) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn danh hiệu tập thể.");
        String titleNote = r.titleNote() == null ? "" : r.titleNote().trim();
        if (!t.equals(title(d)) && titleNote.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Danh hiệu tập thể khác đề nghị của đơn vị — nhập lý do.");
        u.setSchoolCriteriaJson(r.schoolCriteriaJson());
        u.setAppraisalScore(totalI);
        u.setAppraisalRating(r.rating());
        u.setAppraisalComment(r.rating() != u.getProposedRating() ? ratingNote : null);
        unitEvaluationRepository.save(u);
        d.setSchoolCollectiveTitle(t);
        d.setSchoolCollectiveNote(t.equals(title(d)) ? null : titleNote);
        dossierRepository.save(d);
        return getCollective(d.getId());
    }

    // ── ①b Kết luận: Thông qua (đủ điều kiện) / Trả về cả khoa ──

    /** Những việc còn thiếu trước khi Thông qua (rỗng = được Thông qua). */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public List<String> missing(String dossierId) {
        EmulationDossier d = dossier(dossierId);
        List<Map<String, Object>> rows = (List<Map<String, Object>>) get(dossierId).get("rows");
        List<String> out = new ArrayList<>();
        List<String> notReviewed = new ArrayList<>(), failed = new ArrayList<>();
        int noIV = 0;
        for (var r : rows) {
            String name = String.valueOf(r.get("fullName"));
            boolean a = "A".equals(r.get("cstdcsGroup"));
            if (a && !Boolean.TRUE.equals(r.get("schoolReviewed"))) notReviewed.add(name);
            Object c = r.get("schoolComment");
            if (c == null || String.valueOf(c).isBlank()) noIV++;
            var check = (Map<String, Object>) r.get(a ? "cstdcsCheck" : "ldttCheck");
            if ((a || Boolean.TRUE.equals(r.get("ldtt"))) && !Boolean.TRUE.equals(check.get("eligible"))) failed.add(name);
        }
        if (!notReviewed.isEmpty()) out.add("Chưa xem hồ sơ CSTĐCS: " + String.join(", ", notReviewed));
        if (noIV > 0) out.add("Chưa có mục IV (nhận xét của Nhà trường): " + noIV + " người");
        if (!failed.isEmpty()) out.add("Không đạt tiêu chuẩn danh hiệu được đề nghị: " + String.join(", ", failed) + " — cần trả về đơn vị");
        var u = unitEvaluationRepository.findByPeriodIdAndDepartmentId(d.getPeriod().getId(), d.getDepartmentId()).orElse(null);
        if (u == null || u.getSchoolCriteriaJson() == null || u.getAppraisalRating() == null)
            out.add("Chưa chấm Mẫu 07 và chọn xếp loại đơn vị của Nhà trường");
        if (d.getSchoolCollectiveTitle() == null) out.add("Chưa chốt danh hiệu tập thể");
        return out;
    }

    @Transactional
    public Map<String, Object> conclude(String dossierId, boolean approve, String reason) {
        EmulationDossier d = dossier(dossierId);
        if (!editable(d)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không ở trạng thái chờ thẩm định.");
        String text = reason == null ? "" : reason.trim();
        if (approve && !SIMPLE_SCHOOL) {
            List<String> m = missing(dossierId);
            if (!m.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa Thông qua được: " + String.join("; ", m) + ".");
        } else if (text.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập lý do trả về.");
        }
        var req = new fit.iuh.evaluation.dto.CouncilReviewRequestDto();
        req.setDossierId(dossierId);
        req.setReviewStatus(approve ? fit.iuh.evaluation.entity.enums.CouncilReviewStatus.APPROVED
                : fit.iuh.evaluation.entity.enums.CouncilReviewStatus.RETURNED);
        req.setComments(text.isEmpty() ? null : text);
        appraisalService.reviewDossier(req, access.currentUser().getPersonalId());
        String code = departmentRepository.findById(d.getDepartmentId()).map(fit.iuh.shared.entity.Department::getDepartmentCode).orElse(null);
        events.publishEvent(fit.iuh.evaluation.event.NotifyEvent.to(fit.iuh.evaluation.event.NotifyEvent.Audience.UNIT_APPROVERS, code,
                approve ? "DOSSIER_APPROVED" : "DOSSIER_RETURNED",
                approve ? "Hồ sơ thi đua đã được Nhà trường thông qua" : "Hồ sơ thi đua bị Nhà trường trả về",
                approve ? "Hồ sơ " + d.getPeriod().getName() + " đã qua bước thẩm định của Nhà trường."
                        : "Lý do: " + text + ". Đơn vị sửa và nộp lại hồ sơ.",
                "/unit/emulation-proposal?tab=submit", null));
        return Map.of("status", approve ? "COUNCIL_APPROVED" : "RETURNED");
    }

    // ── ③ Chốt danh sách · ④ Ký & ban hành ──

    private static final Map<String, String> TITLE_LABEL = Map.of(
            "TITLE_LDTT_TT", "Tập thể Lao động tiên tiến", "TITLE_LDXS_TT", "Tập thể Lao động xuất sắc");
    private static final Map<String, fit.iuh.evaluation.history.AchievementCode> TITLE_CODE = Map.of(
            "TITLE_LDTT_TT", fit.iuh.evaluation.history.AchievementCode.TAP_THE_LAO_DONG_TIEN_TIEN,
            "TITLE_LDXS_TT", fit.iuh.evaluation.history.AchievementCode.TAP_THE_LAO_DONG_XUAT_SAC);

    /** Kết quả vòng Hội đồng trường (đã áp bầu lại): evaluationId → candidate. */
    private Map<String, fit.iuh.evaluation.voting.entity.VoteCandidate> schoolRound(String periodId) {
        Map<String, fit.iuh.evaluation.voting.entity.VoteCandidate> out = new LinkedHashMap<>();
        sessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(periodId, null, VoteSessionKind.SCHOOL_CSTDCS)
                .filter(x -> x.getStatus() == VoteSessionStatus.CLOSED || x.getStatus() == VoteSessionStatus.PUBLISHED)
                .ifPresent(x -> {
                    out.put("__session", null);
                    candidateRepository.findBySessionIdOrderByOrderIndexAsc(x.getId()).forEach(c -> { if (c.getEvaluationId() != null) out.put(c.getEvaluationId(), c); });
                });
        return out;
    }

    /** Danh sách chốt từ kết quả thẩm định (①) và Hội đồng trường (②) — chỉ hồ sơ đã Thông qua. */
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Map<String, Object> finalList(String periodId) {
        var pool = pool(periodId);
        var votes = schoolRound(periodId);
        List<Map<String, Object>> people = new ArrayList<>(), collectives = new ArrayList<>();
        for (EmulationDossier d : dossierRepository.findByPeriodIdAndStatus(periodId, EmulationDossierStatus.COUNCIL_APPROVED)) {
            String deptName = departmentRepository.findById(d.getDepartmentId()).map(fit.iuh.shared.entity.Department::getDepartmentName).orElse(d.getDepartmentId());
            for (var r : (List<Map<String, Object>>) get(d.getId()).get("rows")) {
                var vote = votes.get((String) r.get("evaluationId"));
                boolean cstdcs = "A".equals(r.get("cstdcsGroup")) || ("B".equals(r.get("cstdcsGroup")) && vote != null && Boolean.TRUE.equals(vote.getIsPassed()));
                Map<String, Object> m = new LinkedHashMap<>(r);
                m.put("departmentId", d.getDepartmentId());
                m.put("departmentName", deptName);
                m.put("finalRating", r.get("schoolRating") != null ? r.get("schoolRating") : r.get("unitRating"));
                m.put("isLdtt", Boolean.TRUE.equals(r.get("ldtt")) || cstdcs);
                m.put("isCstdcs", cstdcs);
                people.add(m);
            }
            var u = unitEvaluationRepository.findByPeriodIdAndDepartmentId(periodId, d.getDepartmentId()).orElse(null);
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("departmentId", d.getDepartmentId());
            c.put("departmentName", deptName);
            // Nhà trường chưa chốt (chế độ đơn giản) → giữ kết quả đơn vị đề nghị
            String t = d.getSchoolCollectiveTitle() != null ? d.getSchoolCollectiveTitle() : title(d);
            c.put("rating", u == null ? null : u.getAppraisalRating() != null ? u.getAppraisalRating() : u.getProposedRating());
            c.put("title", t);
            c.put("titleLabel", TITLE_LABEL.get(t));
            collectives.add(c);
        }
        List<Map<String, Object>> candidates = new ArrayList<>();
        votes.forEach((id, c) -> {
            if (c == null) return;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("evaluationId", id);
            m.put("fullName", c.getNomineeName());
            m.put("departmentName", c.getDepartmentName());
            m.put("agree", c.getAgreeVotes());
            m.put("ratio", c.getVoteRatio());
            m.put("passed", c.getIsPassed());
            candidates.add(m);
        });
        var session = sessionRepository.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(periodId, null, VoteSessionKind.SCHOOL_CSTDCS).orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("pool", pool);
        out.put("voteFinished", votingService.schoolVoteFinished(periodId));
        out.put("meetingDate", session == null ? null : session.getClosedAt());
        out.put("attendeeCount", session == null ? null : session.getAttendeeCount());
        out.put("candidates", candidates);
        out.put("people", people);
        out.put("collectives", collectives);
        return out;
    }

    public record IssueRequest(String periodId, String decisionNumber, String signerTitle, String summary, String signerName) {}

    /** Ký & ban hành (1 lần): QĐ + mục IV Mẫu 01/02 + phần BGH Mẫu 07 dùng chữ ký Profile của CHU_TICH_HD_TRUONG. */
    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> issue(IssueRequest r) {
        User signer = access.currentUser();
        boolean chair = signer.getRoles() != null && signer.getRoles().stream().anyMatch(x -> "CHU_TICH_HD_TRUONG".equals(x.getName()));
        if (SIMPLE_SCHOOL) {
            // QĐ giấy ký ngoài hệ thống: TC-HC ghi nhận số QĐ + người ký, không dùng chữ ký Profile
            if (!chair && !access.isSchool()) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ TC-HC ghi nhận ban hành quyết định.");
            if (r.signerName() == null || r.signerName().isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập họ tên người ký quyết định.");
        } else {
            if (!chair) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Chủ tịch Hội đồng trường (Hiệu trưởng) ký ban hành quyết định.");
            if (signer.getSignatureUrl() == null || signer.getSignatureUrl().isBlank())
                throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có chữ ký trong Hồ sơ cá nhân — cập nhật chữ ký trước khi ký.");
        }
        String number = r.decisionNumber() == null ? "" : r.decisionNumber().trim();
        if (number.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập số quyết định.");
        var period = periodRepository.findById(r.periodId()).orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
        if (decisionRepository.existsByPeriodId(period.getId())) throw new AppException(ErrorCode.DECISION_ALREADY_ISSUED);
        var pool = pool(period.getId());
        if (!pool.ready()) throw new AppException(ErrorCode.INVALID_REQUEST, "Còn hồ sơ chưa thẩm định: " + String.join(", ", pool.pending()) + ".");
        if (!SIMPLE_SCHOOL && !votingService.schoolVoteFinished(period.getId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa xong họp Hội đồng trường (còn vòng đang mở hoặc người bằng phiếu cần bầu lại).");
        Map<String, Object> list = finalList(period.getId());
        List<Map<String, Object>> people = (List<Map<String, Object>>) list.get("people");
        List<Map<String, Object>> collectives = (List<Map<String, Object>>) list.get("collectives");
        if (collectives.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa có hồ sơ đơn vị nào được Thông qua.");

        Date now = new Date();
        int ldtt = (int) people.stream().filter(p -> Boolean.TRUE.equals(p.get("isLdtt"))).count();
        int cstdcs = (int) people.stream().filter(p -> Boolean.TRUE.equals(p.get("isCstdcs"))).count();
        int coll = (int) collectives.stream().filter(c -> TITLE_LABEL.containsKey(String.valueOf(c.get("title")))).count();
        var decision = decisionRepository.save(fit.iuh.evaluation.entity.EmulationDecision.builder()
                .period(period).decisionNumber(number).signDate(now)
                .signerName(SIMPLE_SCHOOL ? r.signerName().trim() : signer.getFullName())
                .signerTitle(r.signerTitle() == null || r.signerTitle().isBlank() ? "HIỆU TRƯỞNG" : r.signerTitle().trim())
                .summary(r.summary()).signerId(signer.getId()).signature(SIMPLE_SCHOOL ? null : signer.getSignatureUrl())
                .totalLdttCount(ldtt).totalCstdcsCount(cstdcs).totalCollectiveCount(coll)
                .status(fit.iuh.evaluation.entity.enums.EmulationDecisionStatus.ISSUED).issuedAt(now)
                .createdBy(signer.getPersonalId()).build());

        // cá nhân: kết quả chính thức + lịch sử (xếp loại, LĐTT, CSTĐCS — người CSTĐCS ghi cả 2 danh hiệu)
        java.time.LocalDate day = java.time.LocalDate.now();
        String authority = "Hiệu trưởng Trường Đại học Công nghiệp TP. Hồ Chí Minh";
        List<fit.iuh.evaluation.history.AchievementRecord> history = new ArrayList<>();
        java.util.function.BiFunction<fit.iuh.evaluation.history.AchievementCode, String[], fit.iuh.evaluation.history.AchievementRecord> rec = (code, who) ->
                fit.iuh.evaluation.history.AchievementRecord.builder()
                        .subjectType(who[0] != null ? fit.iuh.evaluation.history.AchievementRecord.SubjectType.PERSON : fit.iuh.evaluation.history.AchievementRecord.SubjectType.UNIT)
                        .userId(who[0]).departmentId(who[1]).kind(code.getKind()).academicYear(period.getAcademicYear())
                        .code(code).content(code.getLabel()).decisionNumber(number).decisionDate(day).issuingAuthority(authority)
                        .source(fit.iuh.evaluation.history.AchievementRecord.Source.SYSTEM)
                        .status(fit.iuh.evaluation.history.AchievementRecord.Status.VERIFIED)
                        .reviewedBy(signer.getPersonalId()).reviewedAt(java.time.Instant.now()).createdBy(signer.getPersonalId()).build();
        List<PersonalEvaluation> finals = new ArrayList<>();
        for (var p : people) {
            String userId = (String) p.get("userId");
            Object rating = p.get("finalRating");
            if (rating != null) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.valueOf(String.valueOf(rating)), new String[]{userId, null}));
            // một năm một danh hiệu: CSTĐCS (đã gồm LĐTT) hoặc LĐTT
            if (Boolean.TRUE.equals(p.get("isCstdcs"))) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.CHIEN_SI_THI_DUA_CO_SO, new String[]{userId, null}));
            else if (Boolean.TRUE.equals(p.get("isLdtt"))) history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.LAO_DONG_TIEN_TIEN, new String[]{userId, null}));
            evaluationRepository.findById((String) p.get("evaluationId")).ifPresent(e -> {
                if (e.getStatus() != null && e.getStatus().isApprovedForEmulation()) {
                    e.setStatus(fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus.FINAL_APPROVED);
                    finals.add(e);
                }
            });
        }
        evaluationRepository.saveAll(finals);
        // đơn vị: xếp loại Nhà trường chốt + danh hiệu tập thể
        for (var c : collectives) {
            String deptId = (String) c.get("departmentId");
            if (c.get("rating") != null)
                history.add(rec.apply(fit.iuh.evaluation.history.AchievementCode.valueOf(String.valueOf(c.get("rating"))), new String[]{null, deptId}));
            var code = TITLE_CODE.get(String.valueOf(c.get("title")));
            if (code != null) history.add(rec.apply(code, new String[]{null, deptId}));
        }
        historyRepository.saveAll(history);

        period.setStatus(fit.iuh.evaluation.entity.enums.PeriodStatus.ARCHIVED);
        periodRepository.save(period);
        events.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(people.stream().map(p -> (String) p.get("userId")).toList(),
                "DECISION_ISSUED", "Đã ban hành quyết định khen thưởng " + period.getAcademicYear(),
                "Quyết định số " + number + " đã được ký. Xem kết quả xếp loại và danh hiệu của bạn.", "/evaluation/my-dossier", "DECISION_ISSUED:" + decision.getId()));
        return decision(period.getId());
    }

    /** Quyết định đã ban hành + chữ ký + danh sách (null nếu chưa ban hành). Ai đăng nhập cũng xem được (công bố). */
    @Transactional(readOnly = true)
    public Map<String, Object> decision(String periodId) {
        var d = decisionRepository.findByPeriodId(periodId).orElse(null);
        if (d == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", d.getId());
        out.put("periodId", periodId);
        out.put("academicYear", d.getPeriod().getAcademicYear());
        out.put("decisionNumber", d.getDecisionNumber());
        out.put("signDate", d.getSignDate());
        out.put("signerName", d.getSignerName());
        out.put("signerTitle", d.getSignerTitle());
        out.put("signature", d.getSignature());
        out.put("summary", d.getSummary());
        out.put("totalLdttCount", d.getTotalLdttCount());
        out.put("totalCstdcsCount", d.getTotalCstdcsCount());
        out.put("totalCollectiveCount", d.getTotalCollectiveCount());
        return out;
    }
}
