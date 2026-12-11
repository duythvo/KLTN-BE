package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.council.CouncilScoringRules;
import fit.iuh.innovation.service.innovation.InnovationAccess;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Kết quả AI kiểm tra trùng của một sáng kiến — ai xem được sáng kiến thì xem được kết quả (InnovationAccess). */
@RestController
@RequestMapping("/api/innovations/{innovationId}/duplicate-check")
@RequiredArgsConstructor
public class DuplicateCheckController {
    static final int MAX_EXPLAINS_PER_USER_PER_DAY = 20;

    private final DuplicateCheckRepository checks;
    private final DuplicateCheckService service;
    private final InnovationRepository innovations;
    private final InnovationAccess access;
    private final AiClient ai;
    private final ObjectMapper json;
    // shortcut: đếm lượt [Giải thích] trong RAM (mất khi khởi động lại) — đủ chặn spam; cần chính xác hơn thì lưu DB
    private final Map<String, Integer> explains = new ConcurrentHashMap<>();

    /** status null: chưa kiểm tra lần nào. result: kết quả của KLTN-AI (level, candidates…). */
    public record View(boolean enabled, String status, String level, Instant checkedAt, String error, Map<String, Object> result) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<View> get(@PathVariable String innovationId) {
        readable(innovationId);
        var c = checks.findById(innovationId).orElse(null);
        Map<String, Object> result = c == null || c.getResultJson() == null ? null
                : service.annotate(innovationId, json.readValue(c.getResultJson(), new TypeReference<Map<String, Object>>() {}), access.viewer());
        View view = c == null ? new View(ai.enabled(), null, null, null, null, null)
                : new View(ai.enabled(), c.getStatus().name(), c.getLevel(), c.getCheckedAt(), c.getError(), result);
        return ApiResponse.<View>builder().result(view).build();
    }

    @PostMapping
    @Transactional(readOnly = true)
    public ApiResponse<Void> recheck(@PathVariable String innovationId) {
        Innovation idea = readable(innovationId);
        if (idea.getStatus() != fit.iuh.innovation.entity.enums.InnovationStatus.FINAL_APPROVED
                && InternalAiController.expired(idea.getInnovationRound(), InnovationSchedule.today()))
            throw new MarkerTemplateValidationException("Đợt đã công bố quá " + InternalAiController.KEEP_DAYS_AFTER_PUBLISH
                    + " ngày, sáng kiến không còn trong kho đối chiếu nên không kiểm tra lại được.");
        service.request(innovationId);
        return ApiResponse.<Void>builder().message("Đã đưa vào hàng chờ kiểm tra (khoảng 15 giây).").build();
    }

    /** Tác giả kiểm tra bản nháp trước khi nộp: kết quả trả thẳng, không lưu. Không giữ transaction trong lúc chờ AI. */
    @PostMapping("/draft")
    public ApiResponse<Map<String, Object>> checkDraft(@PathVariable String innovationId) {
        requireAuthor(innovationId);
        var viewer = access.viewer();
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.annotate(innovationId, service.checkDraft(innovationId, viewer.getId()), viewer)).build();
    }

    /** [So sánh] của bản nháp: tô sáng đoạn trùng trong bài mình; chữ bên kia chỉ hiện khi đã công nhận. Không tốn phí. */
    @PostMapping("/draft/compare/{otherId}")
    public ApiResponse<Map<String, Object>> compareDraft(@PathVariable String innovationId, @PathVariable String otherId) {
        requireAuthor(innovationId);
        requireEnabled();
        Map<String, Object> r = callAi(() -> ai.compareDraft(service.draftPayload(innovationId), otherId));
        boolean mine = service.isAuthorOf(otherId, access.viewer());
        return ApiResponse.<Map<String, Object>>builder().result(Boolean.TRUE.equals(r.get("recognized")) || mine ? r : hideOther(r)).build();
    }

    /** [Giải thích] của bản nháp: LLM nêu phần nào của bài mình giống và hướng sửa (không cache, tính lượt như Giải thích). */
    @PostMapping("/draft/explain/{otherId}")
    public ApiResponse<Map<String, Object>> explainDraft(@PathVariable String innovationId, @PathVariable String otherId) {
        requireAuthor(innovationId);
        requireEnabled();
        countExplain();
        return ApiResponse.<Map<String, Object>>builder().result(callAi(() -> ai.explainDraft(service.draftPayload(innovationId), otherId))).build();
    }

    /** [So sánh]: hai bên theo phần + đoạn trùng nguyên văn. Không tốn phí.
     *  Tác giả không xem được chữ của sáng kiến cùng đợt chưa công nhận (bài chưa công bố của người khác). */
    @GetMapping("/compare/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> compare(@PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        boolean hide = hiddenFromViewer(innovationId, otherId, candidate);
        Map<String, Object> r = callAi(() -> ai.compare(innovationId, otherId));
        return ApiResponse.<Map<String, Object>>builder().result(hide ? hideOther(r) : r).build();
    }

    /** Lời giải thích đã lưu của cặp (miễn phí, không gọi LLM, không trừ lượt). cached=false: chưa có hoặc nội dung đã đổi. */
    @GetMapping("/explain/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> cachedExplanation(@PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        boolean author = hiddenFromViewer(innovationId, otherId, candidate);
        // đọc đúng bản cache của người xem (tác giả có bản riêng không lộ bài chưa công bố — như POST)
        Map<String, Object> r = callAi(() -> ai.cachedExplanation(innovationId, otherId, author));
        if (Boolean.TRUE.equals(r.get("cached")) && author) {
            r = new LinkedHashMap<>(r);
            r.put("level", candidate.get("level"));
        }
        return ApiResponse.<Map<String, Object>>builder().result(r).build();
    }

    /** [Giải thích]: LLM đọc cặp — lần đầu có phí, các lần sau lấy từ cache của AI. */
    @PostMapping("/explain/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> explain(@PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        boolean author = hiddenFromViewer(innovationId, otherId, candidate);
        countExplain();
        Map<String, Object> r = callAi(() -> ai.explain(innovationId, otherId, author));
        if (author) { // mức theo kết quả đã lưu: tác giả và hội đồng thấy cùng một mức
            r = new LinkedHashMap<>(r);
            r.put("level", candidate.get("level"));
        }
        return ApiResponse.<Map<String, Object>>builder().result(r).build();
    }

    private void countExplain() {
        String key = access.viewer().getId() + ":" + InnovationSchedule.today();
        if (explains.merge(key, 1, Integer::sum) > MAX_EXPLAINS_PER_USER_PER_DAY)
            throw new MarkerTemplateValidationException("Bạn đã dùng hết " + MAX_EXPLAINS_PER_USER_PER_DAY + " lượt giải thích hôm nay.");
    }

    private void requireEnabled() {
        if (!ai.enabled()) throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
    }

    private void requireAuthor(String innovationId) {
        Innovation idea = innovations.findById(innovationId).orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        if (!Objects.equals(idea.getCreatedBy(), access.viewer().getPersonalId())) throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    /** Bỏ chữ của bên kia, giữ phần của mình và chỗ tô sáng. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> hideOther(Map<String, Object> r) {
        Map<String, Object> out = new LinkedHashMap<>(r);
        out.put("otherHidden", true);
        out.put("sections", ((List<Map<String, Object>>) r.getOrDefault("sections", List.of())).stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>(s);
            m.put("b", Map.of("text", "", "spans", List.of()));
            return m;
        }).toList());
        return out;
    }

    private Innovation readable(String id) {
        Innovation idea = innovations.findById(id).orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        access.requireRead(idea);
        return idea;
    }

    /** Chỉ so với sáng kiến nằm trong kết quả kiểm tra — không dùng để đọc sáng kiến tuỳ ý. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> requireCandidate(String innovationId, String otherId) {
        readable(innovationId);
        requireEnabled();
        var c = checks.findById(innovationId).orElse(null);
        Map<String, Object> result = c == null || c.getResultJson() == null ? Map.of()
                : json.readValue(c.getResultJson(), new TypeReference<Map<String, Object>>() {});
        if (!(result.get("candidates") instanceof List<?> list)) throw new AppException(ErrorCode.UNAUTHORIZED);
        return list.stream().filter(x -> x instanceof Map<?, ?> m && otherId.equals(m.get("documentId")))
                .map(x -> (Map<String, Object>) x).findFirst().orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    /** Người xem là tác giả bài đang xem, bài kia chưa công nhận và không phải bài của người xem → ẩn nội dung bài kia. */
    private boolean hiddenFromViewer(String innovationId, String otherId, Map<String, Object> candidate) {
        if (Boolean.TRUE.equals(candidate.get("recognized"))) return false;
        var viewer = access.viewer();
        return CouncilScoringRules.isAuthor(innovations.findById(innovationId).orElseThrow(), viewer)
                && !innovations.findById(otherId).map(o -> CouncilScoringRules.isAuthor(o, viewer)).orElse(false);
    }

    private static Map<String, Object> callAi(Supplier<Map<String, Object>> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new MarkerTemplateValidationException("Hết hạn mức AI, vui lòng thử lại sau.");
        } catch (HttpClientErrorException.NotFound e) {
            throw new MarkerTemplateValidationException("Sáng kiến không còn trong kho đối chiếu của AI (chưa đồng bộ, hoặc đợt đã công bố quá 30 ngày).");
        } catch (RestClientException e) {
            throw new MarkerTemplateValidationException("AI tạm thời không phản hồi, vui lòng thử lại sau.");
        }
    }
}
