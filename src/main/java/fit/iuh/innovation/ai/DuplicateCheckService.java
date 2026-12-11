package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import fit.iuh.notification.Notification;
import fit.iuh.notification.NotificationService;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;

/**
 * AI kiểm tra trùng (Phase 19): sau khi nộp / sửa, chờ 10 giây yên (gộp các lần sửa liên tiếp) rồi gửi nội dung sang KLTN-AI,
 * lưu kết quả, báo quản trị khoa và hội đồng đã phân công (≥ Nghi trùng). Chỉ tham khảo — lỗi AI không ảnh hưởng nghiệp vụ.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DuplicateCheckService {
    // gom các lần lưu liên tiếp của một lần nộp (sáng kiến + từng biểu mẫu) thành một lần kiểm tra
    static final Duration QUIET = Duration.ofSeconds(10);
    static final int MAX_CHECKS_PER_DAY = 5;
    static final int RETRY_PER_NIGHT = 50;
    static final List<String> LEVELS = List.of("NONE", "SAME_TOPIC", "SUSPECTED", "DUPLICATE");
    private static final Set<String> TEXT_TYPES = Set.of("text", "textarea");

    private final AiClient ai;
    private final DuplicateCheckRepository checks;
    private final InnovationRepository innovations;
    private final fit.iuh.innovation.repository.innovation.InnovationRoundRepository rounds;
    private final GeneratedDocumentRepository documents;
    private final TemplateSourceResolver templates;
    private final NotificationService notifications;
    private final UserRepository users;
    private final fit.iuh.innovation.repository.council.CouncilInnovationRepository councilAssignments;
    private final TransactionTemplate tx;
    private final ObjectMapper json;

    // shortcut: hàng chờ trong RAM — khởi động lại thì mất; đồng bộ đêm (bước 5) kiểm tra lại sáng kiến chưa có kết quả
    private final Map<String, Instant> pending = new ConcurrentHashMap<>();

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChanged(AiEvents.InnovationChanged e) {
        if (!ai.enabled()) return;
        pending.put(e.innovationId(), Instant.now());
        markPending(e.innovationId());
    }

    /** Trang chi tiết thấy "Đang kiểm tra…" ngay khi nộp / sửa (lượt chạy thật sau 10 giây yên). */
    private void markPending(String id) {
        // transaction riêng: bên gọi (API kiểm tra lại) đang ở transaction chỉ đọc
        var own = new TransactionTemplate(tx.getTransactionManager());
        own.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            own.executeWithoutResult(s -> {
                if (!innovations.existsById(id)) return;
                var check = checks.findById(id).orElseGet(() -> { var c = new DuplicateCheck(); c.setInnovationId(id); return c; });
                check.setStatus(DuplicateCheck.Status.PENDING);
                checks.save(check);
            });
        } catch (RuntimeException ex) { log.warn("AI: không ghi được trạng thái chờ của {}: {}", id, ex.toString()); }
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeleted(AiEvents.InnovationDeleted e) {
        pending.remove(e.innovationId());
        try { notifications.deleteByLinks(Set.of(Notification.Type.DUPLICATE_SUSPECTED), List.of("/innovations/" + e.innovationId())); }
        catch (RuntimeException ex) { log.warn("AI: không xoá được thông báo trùng của {}: {}", e.innovationId(), ex.toString()); }
        if (!ai.enabled()) return;
        try { ai.delete(e.innovationId()); } catch (RuntimeException ex) { log.warn("AI: không xoá được {} khỏi kho đối chiếu: {}", e.innovationId(), ex.getMessage()); }
    }

    /** Đồng bộ đêm (2 giờ, sau khi công bố đợt lúc 0 giờ): AI kéo lại kho; sáng kiến đã nộp chưa có kết quả / lỗi → kiểm tra lại. */
    @Scheduled(cron = "${ai.sync-cron:0 0 2 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void nightly() {
        if (!ai.enabled()) return;
        try { ai.syncRun(false); } catch (RuntimeException ex) { log.warn("AI: không chạy được đồng bộ: {}", ex.toString()); }
        Instant due = Instant.now().minus(QUIET);
        checks.idsToRetry(InnovationStatus.SUBMITTED, org.springframework.data.domain.PageRequest.of(0, RETRY_PER_NIGHT))
                .forEach(id -> pending.putIfAbsent(id, due));
    }

    /** 3 giờ (sau đồng bộ 2 giờ): đợt vừa hết hạn nộp hôm qua → tự rà soát cả đợt. */
    @Scheduled(cron = "${ai.scan-cron:0 0 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void scanClosedRounds() {
        if (!ai.enabled()) return;
        LocalDate today = InnovationSchedule.today();
        List<String> closed = tx.execute(s -> rounds.findAll().stream()
                .filter(r -> InnovationSchedule.canSubmit(r, today.minusDays(1)) && !InnovationSchedule.canSubmit(r, today))
                .map(r -> r.getId()).toList());
        for (String roundId : closed) {
            try { ai.scanStart(roundId); log.info("AI: bắt đầu rà soát trùng đợt {}", roundId); }
            catch (RuntimeException ex) { log.warn("AI: không rà soát được đợt {}: {}", roundId, ex.toString()); }
        }
    }

    /** Kiểm tra lại theo yêu cầu (nút trên trang chi tiết) — vẫn qua giới hạn lần / ngày. */
    public void request(String innovationId) {
        if (!ai.enabled()) throw new fit.iuh.shared.exception.MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
        pending.put(innovationId, Instant.now().minus(QUIET));
        markPending(innovationId);
    }

    @Scheduled(fixedDelay = 5_000)
    public void drain() {
        Instant cutoff = Instant.now().minus(QUIET);
        for (var e : List.copyOf(pending.entrySet()))
            if (e.getValue().isBefore(cutoff) && pending.remove(e.getKey(), e.getValue())) run(e.getKey());
    }

    void run(String id) {
        Map<String, Object> payload = tx.execute(s -> start(id));
        if (payload == null) return;
        try {
            Map<String, Object> result = ai.check(payload);
            String level = Objects.toString(result.get("level"), "NONE");
            String before = tx.execute(s -> finish(id, DuplicateCheck.Status.DONE, level, json.writeValueAsString(result), null));
            if (rank(level) >= rank("SUSPECTED") && rank(level) > rank(before)) {
                try { notify(id, level); } catch (RuntimeException ex) { log.warn("AI: không gửi được thông báo trùng {}", id, ex); }
            }
        } catch (RuntimeException ex) {
            log.warn("AI: kiểm tra trùng {} lỗi: {}", id, ex.toString());
            String msg = ex instanceof org.springframework.web.client.HttpClientErrorException.TooManyRequests
                    ? "Hết hạn mức AI, sẽ kiểm tra lại sau." : "AI tạm thời không phản hồi, sẽ kiểm tra lại sau.";
            tx.execute(s -> finish(id, DuplicateCheck.Status.FAILED, null, null, msg));
        }
    }

    static final int MAX_DRAFT_CHECKS_PER_DAY = 5;
    // shortcut: đếm lượt kiểm tra nháp và lượt đang chạy trong RAM (mất khi khởi động lại) — đủ chặn spam; cần chính xác thì lưu DB
    private final Map<String, Integer> draftChecks = new ConcurrentHashMap<>();
    private final Set<String> draftRunning = ConcurrentHashMap.newKeySet();

    /** Nội dung bản nháp gửi AI (so sánh / giải thích / kiểm tra nháp). */
    public Map<String, Object> draftPayload(String innovationId) {
        return tx.execute(s -> {
            Innovation idea = innovations.findById(innovationId).orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
            if (idea.getStatus() != InnovationStatus.DRAFT) throw new MarkerTemplateValidationException("Chỉ kiểm tra trước được khi sáng kiến còn là bản nháp.");
            return payload(idea);
        });
    }

    /** Kiểm tra bản nháp (tác giả, trước khi nộp): chạy ngay, không lưu kết quả, AI không ghi kho. */
    public Map<String, Object> checkDraft(String innovationId, String userId) {
        if (!ai.enabled()) throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
        Map<String, Object> payload = draftPayload(innovationId);
        if (!draftRunning.add(userId)) throw new MarkerTemplateValidationException("Đang kiểm tra, vui lòng chờ lượt trước xong.");
        try {
            String key = innovationId + ":" + InnovationSchedule.today();
            if (draftChecks.merge(key, 1, Integer::sum) > MAX_DRAFT_CHECKS_PER_DAY)
                throw new MarkerTemplateValidationException("Sáng kiến này đã kiểm tra trước đủ " + MAX_DRAFT_CHECKS_PER_DAY + " lần hôm nay.");
            return ai.checkDraft(payload);
        } catch (org.springframework.web.client.HttpClientErrorException.TooManyRequests e) {
            throw new MarkerTemplateValidationException("Hết hạn mức AI, vui lòng thử lại sau.");
        } catch (org.springframework.web.client.RestClientException e) {
            throw new MarkerTemplateValidationException("AI tạm thời không phản hồi, vui lòng thử lại sau.");
        } finally {
            draftRunning.remove(userId);
        }
    }

    /** Ứng viên chưa công nhận và không phải bài của người xem → tác giả bài đang xem không được đọc nội dung / lời giải thích hội đồng. */
    static boolean hidden(Map<String, Object> c) {
        return !Boolean.TRUE.equals(c.get("recognized")) && !Boolean.TRUE.equals(c.get("mine"));
    }

    /**
     * Gắn cho từng ứng viên theo người xem: mine (người xem là tác giả/đồng tác giả bài kia), sameAuthor (hai bài chung tác giả),
     * otherStatus (bài kia bị Khoa / Trường từ chối). Người xem là tác giả bài đang xem: bỏ lời giải thích viết cho hội đồng
     * với ứng viên bị ẩn — bấm [Giải thích] để nhận bản chỉ nói về bài của mình.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> annotate(String innovationId, Map<String, Object> r, fit.iuh.shared.entity.User viewer) {
        if (r == null || !(r.get("candidates") instanceof List<?> list) || list.isEmpty()) return r;
        return tx.execute(s -> {
            Innovation idea = innovations.findById(innovationId).orElse(null);
            boolean author = CouncilScoringRules.isAuthor(idea, viewer);
            List<String> ids = list.stream().map(x -> Objects.toString(((Map<String, Object>) x).get("documentId"), null)).filter(Objects::nonNull).toList();
            Map<String, Innovation> others = new HashMap<>();
            innovations.findAllById(ids).forEach(i -> others.put(i.getId(), i));
            Map<String, Object> out = new LinkedHashMap<>(r);
            out.put("candidates", list.stream().map(x -> {
                Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) x);
                Innovation other = others.get(Objects.toString(m.get("documentId"), ""));
                m.put("mine", CouncilScoringRules.isAuthor(other, viewer));
                m.put("sameAuthor", shareAuthor(idea, other));
                m.put("otherStatus", other != null && (other.getStatus() == InnovationStatus.KHOA_REJECTED
                        || other.getStatus() == InnovationStatus.TRUONG_REJECTED) ? other.getStatus().name() : null);
                if (author && hidden(m)) {
                    m.put("explanation", null);
                    m.put("overlappingSections", List.of());
                    m.put("explanationSource", "ON_DEMAND");
                }
                return m;
            }).toList());
            return out;
        });
    }

    /** Người dùng là tác giả / đồng tác giả của sáng kiến (gọi được ngoài transaction). */
    public boolean isAuthorOf(String innovationId, fit.iuh.shared.entity.User user) {
        return Boolean.TRUE.equals(tx.execute(s -> innovations.findById(innovationId).map(i -> CouncilScoringRules.isAuthor(i, user)).orElse(false)));
    }

    /** Hai sáng kiến có chung tác giả chính hoặc đồng tác giả. */
    static boolean shareAuthor(Innovation a, Innovation b) {
        if (a == null || b == null) return false;
        if (CouncilScoringRules.isAuthor(b, a.getUser())) return true;
        return a.getCoInnovation() != null && a.getCoInnovation().stream().anyMatch(c -> CouncilScoringRules.isAuthor(b, c.getUser()));
    }

    private static int rank(String level) { return level == null ? -1 : LEVELS.indexOf(level); }

    /** Ghi PENDING + đếm lượt; trả nội dung gửi AI (null: bỏ qua — nháp, đã xoá, hết lượt hôm nay). */
    private Map<String, Object> start(String id) {
        Innovation idea = innovations.findById(id).orElse(null);
        if (idea == null || idea.getStatus() == InnovationStatus.DRAFT) return null;
        DuplicateCheck check = checks.findById(id).orElseGet(() -> { var c = new DuplicateCheck(); c.setInnovationId(id); return c; });
        LocalDate today = InnovationSchedule.today();
        if (!today.equals(check.getCheckDay())) { check.setCheckDay(today); check.setCheckCount(0); }
        if (check.getCheckCount() >= MAX_CHECKS_PER_DAY) {
            check.setStatus(DuplicateCheck.Status.LIMITED);
            checks.save(check);
            return null;
        }
        check.setCheckCount(check.getCheckCount() + 1);
        check.setStatus(DuplicateCheck.Status.PENDING);
        checks.save(check);
        return payload(idea);
    }

    /** Lưu kết quả; trả mức của lần trước (để chỉ báo khi mức tăng). */
    private String finish(String id, DuplicateCheck.Status status, String level, String resultJson, String error) {
        DuplicateCheck check = checks.findById(id).orElse(null);
        if (check == null) return null; // sáng kiến vừa bị xoá
        String before = check.getLevel();
        check.setStatus(status);
        check.setError(error);
        if (status == DuplicateCheck.Status.DONE) {
            check.setLevel(level);
            check.setResultJson(resultJson);
            check.setCheckedAt(Instant.now());
        }
        checks.save(check);
        return before;
    }

    /** Nội dung gửi AI: tên, mô tả, các ô văn bản người dùng tự nhập. Không gửi "Dữ liệu hệ thống" (tên, email tác giả…). */
    Map<String, Object> payload(Innovation idea) {
        List<Map<String, String>> fields = new ArrayList<>();
        for (var doc : documents.findByInnovationId(idea.getId())) {
            if (doc.getTemplateVersion() == null || doc.getInputValuesJson() == null) continue;
            Map<String, Object> values = json.readValue(doc.getInputValuesJson(), new TypeReference<Map<String, Object>>() {});
            for (var f : templates.fields(doc.getTemplateVersion())) {
                if (f.source() != null || f.smartType() != null || !TEXT_TYPES.contains(f.type())) continue;
                if (values.get(f.name()) instanceof String v && !v.isBlank())
                    fields.add(Map.of("key", f.name(), "label", f.label() == null ? f.name() : f.label(), "value", v));
            }
        }
        var round = idea.getInnovationRound();
        var dept = idea.getUser() == null ? null : idea.getUser().getDepartment();
        Map<String, Object> p = new HashMap<>();
        p.put("id", idea.getId());
        p.put("title", idea.getInnovationName());
        p.put("basicText", idea.getBasicText());
        p.put("status", idea.getStatus().name());
        p.put("recognized", idea.getStatus() == InnovationStatus.FINAL_APPROVED);
        p.put("roundId", round == null ? null : round.getId());
        p.put("academicYear", round == null ? null : round.getAcedamicYear());
        p.put("departmentId", dept == null ? null : dept.getId());
        p.put("departmentName", dept == null ? null : dept.getDepartmentName());
        p.put("fields", fields);
        p.put("submittedAt", idea.getSubmittedAt() == null ? null : idea.getSubmittedAt().toInstant().toString());
        return p;
    }

    private void notify(String id, String level) {
        tx.executeWithoutResult(s -> innovations.findById(id).ifPresent(idea -> {
            Set<String> to = new LinkedHashSet<>();
            var dept = idea.getUser() == null ? null : idea.getUser().getDepartment();
            if (dept != null) users.findAllByDepartment_IdAndRoles_Name(dept.getId(), PredefinedRole.QUAN_TRI_VIEN_KHOA)
                    .forEach(u -> to.add(u.getId()));
            // hội đồng đã được phân công sáng kiến này (trừ tác giả / đồng tác giả): họ là người chấm
            councilAssignments.findByInnovation_Id(id).forEach(ci -> ci.getCouncil().getCouncilMembers().stream()
                    .map(m -> m.getUser()).filter(u -> u != null && !CouncilScoringRules.isAuthor(idea, u))
                    .forEach(u -> to.add(u.getId())));
            // không báo tác giả: đã tự kiểm tra ở bản nháp, nộp rồi cũng không sửa được
            String title = ("DUPLICATE".equals(level) ? "Sáng kiến có thể trùng cao: " : "Sáng kiến nghi trùng: ") + idea.getInnovationName();
            notifications.send(to.stream().map(userId -> new NotificationService.Message(userId, title,
                    "AI phát hiện sáng kiến tương tự với sáng kiến đã có. Kết quả chỉ mang tính tham khảo — mở sáng kiến để xem chi tiết.",
                    Notification.Type.DUPLICATE_SUSPECTED, "/innovations/" + id, "DUP:" + id + ":" + level + ":" + userId)).toList());
        }));
    }
}
