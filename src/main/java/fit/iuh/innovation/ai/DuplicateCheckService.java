package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * AI tìm sáng kiến tương tự (Phase 19, rút gọn 2026-12-13): sau khi nộp / sửa, chờ 10 giây yên (gộp
 * các lần sửa liên tiếp) rồi gửi nội dung sang KLTN-AI, lưu 3 sáng kiến giống nhất. AI không kết
 * luận trùng, không gửi thông báo; lỗi AI không ảnh hưởng nghiệp vụ.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DuplicateCheckService {
    // gom các lần lưu liên tiếp của một lần nộp (sáng kiến + từng biểu mẫu) thành một lần kiểm tra
    static final Duration QUIET = Duration.ofSeconds(10);
    static final int MAX_CHECKS_PER_DAY = 5;
    static final int RETRY_PER_NIGHT = 50;
    private static final Set<String> TEXT_TYPES = Set.of("text", "textarea");

    private final AiClient ai;
    private final DuplicateCheckRepository checks;
    private final InnovationRepository innovations;
    private final InnovationRoundRepository rounds;
    private final GeneratedDocumentRepository documents;
    private final TemplateSourceResolver templates;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final fit.iuh.innovation.service.innovation.InnovationAccess access;

    // hàng chờ trong RAM; khởi động lại thì nạp lại từ các dòng PENDING trong DB (restorePending)
    // shortcut: nhiều BE chung DB cùng bật AI thì có thể kiểm tra trùng lượt nhau
    // — chạy nhiều bản BE thì khoá dòng khi lấy việc
    private final Map<String, Instant> pending = new ConcurrentHashMap<>();

    /**
     * BE dừng khi bài đang chờ / đang chạy → dòng PENDING còn trong DB: đưa lại vào hàng chờ, kẻo
     * kẹt "Đang tìm".
     */
    @EventListener(ApplicationReadyEvent.class)
    public void restorePending() {
        if (!ai.enabled()) return;
        Instant due = Instant.now().minus(QUIET);
        // lỗi ở đây không được làm BE dừng khởi động
        try {
            checks.idsByStatus(DuplicateCheck.Status.PENDING)
                    .forEach(id -> pending.putIfAbsent(id, due));
        } catch (RuntimeException ex) {
            log.warn("AI: không nạp lại được hàng chờ: {}", ex.toString());
        }
    }

    /** Sau khi lưu sáng kiến (sau commit): đưa vào hàng chờ kiểm tra trùng. */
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
        own.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            own.executeWithoutResult(
                    s -> {
                        if (!innovations.existsById(id)) return;
                        var check =
                                checks.findById(id)
                                        .orElseGet(
                                                () -> {
                                                    var c = new DuplicateCheck();
                                                    c.setInnovationId(id);
                                                    return c;
                                                });
                        check.setStatus(DuplicateCheck.Status.PENDING);
                        checks.save(check);
                    });
        } catch (RuntimeException ex) {
            log.warn("AI: không ghi được trạng thái chờ của {}: {}", id, ex.toString());
        }
    }

    /** Sáng kiến bị xóa: bỏ khỏi hàng chờ và xóa khỏi kho đối chiếu của AI. */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeleted(AiEvents.InnovationDeleted e) {
        pending.remove(e.innovationId());
        if (!ai.enabled()) return;
        try {
            ai.delete(e.innovationId());
        } catch (RuntimeException ex) {
            log.warn(
                    "AI: không xoá được {} khỏi kho đối chiếu: {}",
                    e.innovationId(),
                    ex.getMessage());
        }
    }

    /**
     * Đồng bộ đêm (2 giờ, sau khi công bố đợt lúc 0 giờ): AI kéo lại kho; sáng kiến còn trong kho
     * chưa có kết quả DONE → kiểm tra lại.
     */
    @Scheduled(cron = "${ai.sync-cron:0 0 2 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void nightly() {
        if (!ai.enabled()) return;
        try {
            ai.syncRun(false);
        } catch (RuntimeException ex) {
            log.warn("AI: không chạy được đồng bộ: {}", ex.toString());
        }
        Instant due = Instant.now().minus(QUIET);
        List<String> expired = new ArrayList<>(tx.execute(s -> expiredRounds()));
        expired.add("-"); // "not in" cần danh sách không rỗng
        checks.idsToRetry(
                        NOT_LISTED,
                        InnovationStatus.FINAL_APPROVED,
                        expired,
                        org.springframework.data.domain.PageRequest.of(0, RETRY_PER_NIGHT))
                .forEach(id -> pending.putIfAbsent(id, due));
    }

    /** Đợt đã công bố (gọi trong transaction: đọc các giai đoạn của đợt). */
    List<String> expiredRounds() {
        LocalDate today = InnovationSchedule.today();
        return rounds.findAll().stream()
                .filter(r -> InternalAiController.expired(r, today))
                .map(r -> r.getId())
                .toList();
    }

    /** Kiểm tra lại theo yêu cầu (nút trên trang chi tiết) — vẫn qua giới hạn lần / ngày. */
    public void request(String innovationId) {
        if (!ai.enabled())
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Chức năng AI kiểm tra trùng đang tắt.");
        pending.put(innovationId, Instant.now().minus(QUIET));
        markPending(innovationId);
    }

    /** Chạy kiểm tra cho các bài trong hàng chờ đã "yên" đủ lâu (không bị sửa tiếp). */
    @Scheduled(fixedDelay = 5_000)
    public void drain() {
        Instant cutoff = Instant.now().minus(QUIET);
        for (var e : List.copyOf(pending.entrySet()))
            if (e.getValue().isBefore(cutoff) && pending.remove(e.getKey(), e.getValue()))
                run(e.getKey());
    }

    void run(String id) {
        Map<String, Object> payload = tx.execute(s -> start(id));
        if (payload == null) return;
        try {
            Map<String, Object> result = ai.check(payload);
            tx.executeWithoutResult(
                    s -> finish(id, statusOf(result), json.writeValueAsString(result), null));
        } catch (RuntimeException ex) {
            log.warn("AI: kiểm tra trùng {} lỗi: {}", id, ex.toString());
            String msg =
                    ex
                                    instanceof
                                    org.springframework.web.client.HttpClientErrorException
                                            .TooManyRequests
                            ? "Hết hạn mức AI, sẽ kiểm tra lại sau."
                            : "AI tạm thời không phản hồi, sẽ kiểm tra lại sau.";
            tx.executeWithoutResult(s -> finish(id, DuplicateCheck.Status.FAILED, null, msg));
        }
    }

    /** AI trả method TEXT khi OpenAI không dùng được: danh sách tạm, chưa coi là xong. */
    static DuplicateCheck.Status statusOf(Map<String, Object> result) {
        return "TEXT".equals(result.get("method"))
                ? DuplicateCheck.Status.TEXT_ONLY
                : DuplicateCheck.Status.DONE;
    }

    static final int MAX_DRAFT_CHECKS_PER_DAY = 5;
    // shortcut: đếm lượt kiểm tra nháp và lượt đang chạy trong RAM
    // (mất khi khởi động lại) — đủ chặn spam; cần chính xác thì lưu DB
    private final Map<String, Integer> draftChecks = new ConcurrentHashMap<>();
    private final Set<String> draftRunning = ConcurrentHashMap.newKeySet();

    /** Nội dung bản nháp gửi AI (so sánh / giải thích / kiểm tra nháp). */
    public Map<String, Object> draftPayload(String innovationId) {
        return tx.execute(
                s -> {
                    Innovation idea =
                            innovations
                                    .findById(innovationId)
                                    .orElseThrow(
                                            () -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
                    if (idea.getStatus() != InnovationStatus.DRAFT)
                        throw new MarkerTemplateValidationException(
                                "Chỉ kiểm tra trước được khi sáng kiến còn là bản nháp.");
                    return payload(idea);
                });
    }

    /**
     * Kiểm tra bản nháp (tác giả, trước khi nộp): chạy ngay, không lưu kết quả, AI không ghi kho.
     */
    public Map<String, Object> checkDraft(String innovationId, String userId) {
        if (!ai.enabled())
            throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
        Map<String, Object> payload = draftPayload(innovationId);
        if (!draftRunning.add(userId))
            throw new MarkerTemplateValidationException(
                    "Đang kiểm tra, vui lòng chờ lượt trước xong.");
        try {
            String key = innovationId + ":" + InnovationSchedule.today();
            if (draftChecks.merge(key, 1, Integer::sum) > MAX_DRAFT_CHECKS_PER_DAY)
                throw new MarkerTemplateValidationException(
                        "Sáng kiến này đã kiểm tra trước đủ "
                                + MAX_DRAFT_CHECKS_PER_DAY
                                + " lần hôm nay.");
            return ai.checkDraft(payload);
        } catch (org.springframework.web.client.HttpClientErrorException.TooManyRequests e) {
            throw new MarkerTemplateValidationException("Hết hạn mức AI, vui lòng thử lại sau.");
        } catch (org.springframework.web.client.RestClientException e) {
            throw new MarkerTemplateValidationException(
                    "AI tạm thời không phản hồi, vui lòng thử lại sau.");
        } finally {
            draftRunning.remove(userId);
        }
    }

    static final int SHOWN = 3;
    private static final Set<InnovationStatus> NOT_LISTED =
            EnumSet.of(
                    InnovationStatus.DRAFT,
                    InnovationStatus.KHOA_REJECTED,
                    InnovationStatus.TRUONG_REJECTED);

    /**
     * Kết quả lưu lúc kiểm tra có thể đã cũ → lọc theo trạng thái hiện tại rồi giữ SHOWN bài: bỏ
     * bài đã xoá, nháp, bị Khoa / Trường từ chối, chưa công nhận mà đợt đã công bố. Gắn theo người
     * xem: recognized, sameRound, mine, sameAuthor, canCompare (bài cùng đợt chưa công nhận: chỉ
     * tác giả bài đó hoặc người có quyền đọc nó — không phải tác giả bài đang xem — mới so sánh;
     * không so được thì bỏ cả tên khoa, chỉ còn tên bài).
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> annotate(String innovationId, Map<String, Object> r) {
        if (r == null || !(r.get("candidates") instanceof List<?> list)) return r;
        return tx.execute(
                s -> {
                    var viewer = access.viewer();
                    Innovation idea = innovations.findById(innovationId).orElse(null);
                    boolean viewerIsAuthor = CouncilScoringRules.isAuthor(idea, viewer);
                    List<String> ids =
                            list.stream()
                                    .map(
                                            x ->
                                                    Objects.toString(
                                                            ((Map<String, Object>) x)
                                                                    .get("documentId"),
                                                            null))
                                    .filter(Objects::nonNull)
                                    .toList();
                    Map<String, Innovation> others = new HashMap<>();
                    innovations.findAllById(ids).forEach(i -> others.put(i.getId(), i));
                    LocalDate today = InnovationSchedule.today();
                    Map<String, Object> out = new LinkedHashMap<>(r);
                    out.put(
                            "candidates",
                            list.stream()
                                    .map(x -> new LinkedHashMap<>((Map<String, Object>) x))
                                    .filter(
                                            m ->
                                                    listed(
                                                            others.get(
                                                                    Objects.toString(
                                                                            m.get("documentId"),
                                                                            "")),
                                                            today))
                                    .limit(SHOWN)
                                    .map(
                                            m -> {
                                                Innovation other =
                                                        others.get(
                                                                Objects.toString(
                                                                        m.get("documentId"), ""));
                                                boolean recognized =
                                                        other.getStatus()
                                                                == InnovationStatus.FINAL_APPROVED;
                                                boolean mine =
                                                        CouncilScoringRules.isAuthor(other, viewer);
                                                boolean canCompare =
                                                        recognized
                                                                || mine
                                                                || (!viewerIsAuthor
                                                                        && access.canRead(
                                                                                other, viewer));
                                                m.put("recognized", recognized);
                                                m.put("sameRound", !recognized);
                                                m.put("mine", mine);
                                                m.put("sameAuthor", shareAuthor(idea, other));
                                                m.put("canCompare", canCompare);
                                                if (!canCompare) m.remove("departmentName");
                                                return (Map<String, Object>) m;
                                            })
                                    .toList());
                    return out;
                });
    }

    /**
     * Còn được hiện trong danh sách tương tự: đã công nhận, hoặc đã nộp chưa bị từ chối và đợt chưa
     * công bố.
     */
    static boolean listed(Innovation other, LocalDate today) {
        if (other == null) return false;
        if (other.getStatus() == InnovationStatus.FINAL_APPROVED) return true;
        return !NOT_LISTED.contains(other.getStatus())
                && !InternalAiController.expired(other.getInnovationRound(), today);
    }

    /**
     * Bản nháp chỉ so được với bài đã công nhận hoặc bài của chính người xem (bài cùng đợt của
     * người khác: không xem nội dung).
     */
    public boolean draftComparable(String otherId) {
        return Boolean.TRUE.equals(
                tx.execute(
                        s ->
                                innovations
                                        .findById(otherId)
                                        .map(
                                                o ->
                                                        o.getStatus()
                                                                        == InnovationStatus
                                                                                .FINAL_APPROVED
                                                                || CouncilScoringRules.isAuthor(
                                                                        o, access.viewer()))
                                        .orElse(false)));
    }

    /** Hai sáng kiến có chung tác giả chính hoặc đồng tác giả. */
    static boolean shareAuthor(Innovation a, Innovation b) {
        if (a == null || b == null) return false;
        if (CouncilScoringRules.isAuthor(b, a.getUser())) return true;
        return a.getCoInnovation() != null
                && a.getCoInnovation().stream()
                        .anyMatch(c -> CouncilScoringRules.isAuthor(b, c.getUser()));
    }

    /**
     * Ghi PENDING + đếm lượt; trả nội dung gửi AI (null: bỏ qua — nháp, đã xoá, hết lượt hôm nay).
     */
    private Map<String, Object> start(String id) {
        Innovation idea = innovations.findById(id).orElse(null);
        if (idea == null || idea.getStatus() == InnovationStatus.DRAFT) return null;
        DuplicateCheck check =
                checks.findById(id)
                        .orElseGet(
                                () -> {
                                    var c = new DuplicateCheck();
                                    c.setInnovationId(id);
                                    return c;
                                });
        LocalDate today = InnovationSchedule.today();
        if (!today.equals(check.getCheckDay())) {
            check.setCheckDay(today);
            check.setCheckCount(0);
        }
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

    private void finish(String id, DuplicateCheck.Status status, String resultJson, String error) {
        DuplicateCheck check = checks.findById(id).orElse(null);
        if (check == null) return; // sáng kiến vừa bị xoá
        check.setStatus(status);
        check.setError(error);
        if (resultJson != null) {
            check.setResultJson(resultJson);
            check.setCheckedAt(Instant.now());
        }
        checks.save(check);
    }

    /**
     * Nội dung gửi AI: tên, mô tả, các ô văn bản người dùng tự nhập. Không gửi "Dữ liệu hệ thống"
     * (tên, email tác giả…).
     */
    Map<String, Object> payload(Innovation idea) {
        List<Map<String, String>> fields = new ArrayList<>();
        for (var doc : documents.findByInnovationId(idea.getId())) {
            if (doc.getTemplateVersion() == null || doc.getInputValuesJson() == null) continue;
            Map<String, Object> values =
                    json.readValue(
                            doc.getInputValuesJson(), new TypeReference<Map<String, Object>>() {});
            for (var f : templates.fields(doc.getTemplateVersion())) {
                if (f.source() != null || f.smartType() != null || !TEXT_TYPES.contains(f.type()))
                    continue;
                if (values.get(f.name()) instanceof String v && !v.isBlank())
                    fields.add(
                            Map.of(
                                    "key",
                                    f.name(),
                                    "label",
                                    f.label() == null ? f.name() : f.label(),
                                    "value",
                                    v));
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
        p.put(
                "submittedAt",
                idea.getSubmittedAt() == null
                        ? null
                        : idea.getSubmittedAt().toInstant().toString());
        return p;
    }
}
