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
        Innovation idea = readable(innovationId);
        var c = checks.findById(innovationId).orElse(null);
        Map<String, Object> result = c == null || c.getResultJson() == null ? null
                : json.readValue(c.getResultJson(), new TypeReference<Map<String, Object>>() {});
        if (result != null && CouncilScoringRules.isAuthor(idea, access.viewer())) result = forAuthor(result);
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
        return ApiResponse.<Map<String, Object>>builder().result(service.checkDraft(innovationId, access.viewer().getId())).build();
    }

    /** [So sánh] của bản nháp: tô sáng đoạn trùng trong bài mình; chữ bên kia chỉ hiện khi đã công nhận. Không tốn phí. */
    @PostMapping("/draft/compare/{otherId}")
    public ApiResponse<Map<String, Object>> compareDraft(@PathVariable String innovationId, @PathVariable String otherId) {
        requireAuthor(innovationId);
        requireEnabled();
        Map<String, Object> r = callAi(() -> ai.compareDraft(service.draftPayload(innovationId), otherId));
        return ApiResponse.<Map<String, Object>>builder().result(Boolean.TRUE.equals(r.get("recognized")) ? r : hideOther(r)).build();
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
        boolean hide = !Boolean.TRUE.equals(candidate.get("recognized"))
                && CouncilScoringRules.isAuthor(innovations.findById(innovationId).orElseThrow(), access.viewer());
        Map<String, Object> r = callAi(() -> ai.compare(innovationId, otherId));
        return ApiResponse.<Map<String, Object>>builder().result(hide ? hideOther(r) : r).build();
    }

    /** Lời giải thích đã lưu của cặp (miễn phí, không gọi LLM, không trừ lượt). cached=false: chưa có hoặc nội dung đã đổi. */
    @GetMapping("/explain/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> cachedExplanation(@PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        Map<String, Object> r = callAi(() -> ai.cachedExplanation(innovationId, otherId));
        if (Boolean.TRUE.equals(r.get("cached")) && authorOfUnrecognized(innovationId, candidate)) {
            r = new LinkedHashMap<>(r);
            r.put("level", candidate.get("level"));
        }
        return ApiResponse.<Map<String, Object>>builder().result(r).build();
    }

    /** [Giải thích]: LLM đọc cặp — chỉ lần đầu (hoặc khi một trong hai bài đổi nội dung) mới có phí và mới trừ lượt. */
    @PostMapping("/explain/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> explain(@PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        boolean author = authorOfUnrecognized(innovationId, candidate);
        // đã có lời giải thích cho đúng nội dung hiện tại → trả lại, không gọi LLM, không trừ lượt
        Map<String, Object> hit = callAi(() -> ai.cachedExplanation(innovationId, otherId));
        if (!Boolean.TRUE.equals(hit.get("cached"))) countExplain();
        Map<String, Object> r = Boolean.TRUE.equals(hit.get("cached")) ? hit : callAi(() -> ai.explain(innovationId, otherId, author));
        if (author) { // mức theo kết quả đã lưu: tác giả và hội đồng thấy cùng một mức
            r = new LinkedHashMap<>(r);
            r.put("level", candidate.get("level"));
        }
        return ApiResponse.<Map<String, Object>>builder().result(r).build();
    }

    private boolean authorOfUnrecognized(String innovationId, Map<String, Object> candidate) {
        return !Boolean.TRUE.equals(candidate.get("recognized"))
                && CouncilScoringRules.isAuthor(innovations.findById(innovationId).orElseThrow(), access.viewer());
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

    /** Tác giả: bỏ lời giải thích (viết cho hội đồng, có thể tóm tắt bài kia) với ứng viên chưa công nhận;
     *  tác giả bấm [Giải thích] để nhận bản chỉ nói về bài của mình. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> forAuthor(Map<String, Object> r) {
        if (!(r.get("candidates") instanceof List<?> list)) return r;
        Map<String, Object> out = new LinkedHashMap<>(r);
        out.put("candidates", list.stream().map(x -> {
            Map<String, Object> m = new LinkedHashMap<>((Map<String, Object>) x);
            if (!Boolean.TRUE.equals(m.get("recognized"))) {
                m.put("explanation", null);
                m.put("overlappingSections", List.of());
                m.put("explanationSource", "ON_DEMAND");
            }
            return m;
        }).toList());
        return out;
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
