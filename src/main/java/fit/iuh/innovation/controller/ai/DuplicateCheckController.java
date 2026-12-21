package fit.iuh.innovation.controller.ai;

import fit.iuh.innovation.client.AiClient;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.repository.ai.DuplicateCheckRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.ai.DuplicateCheckService;
import fit.iuh.innovation.service.ai.support.AiRoundRules;
import fit.iuh.innovation.service.innovation.support.InnovationAccess;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Kết quả AI kiểm tra trùng của một sáng kiến — ai xem được sáng kiến thì xem được kết quả
 * (InnovationAccess).
 */
@RestController
@RequestMapping("/api/innovations/{innovationId}/duplicate-check")
@RequiredArgsConstructor
public class DuplicateCheckController {
    private final DuplicateCheckRepository checks;
    private final DuplicateCheckService service;
    private final InnovationRepository innovations;
    private final InnovationAccess access;
    private final AiClient ai;
    private final ObjectMapper json;

    /**
     * status null: chưa kiểm tra lần nào. result: kết quả của KLTN-AI (candidates = 3 sáng kiến
     * giống nhất).
     */
    public record View(
            boolean enabled,
            String status,
            Instant checkedAt,
            String error,
            Map<String, Object> result) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ApiResponse<View> get(@PathVariable String innovationId) {
        readable(innovationId);
        var c = checks.findById(innovationId).orElse(null);
        Map<String, Object> result =
                c == null || c.getResultJson() == null
                        ? null
                        : service.annotate(
                                innovationId,
                                json.readValue(
                                        c.getResultJson(),
                                        new TypeReference<Map<String, Object>>() {}));
        View view =
                c == null
                        ? new View(ai.enabled(), null, null, null, null)
                        : new View(
                                ai.enabled(),
                                c.getStatus().name(),
                                c.getCheckedAt(),
                                c.getError(),
                                result);
        return ApiResponse.<View>builder().result(view).build();
    }

    @PostMapping
    @Transactional(readOnly = true)
    public ApiResponse<Void> recheck(@PathVariable String innovationId) {
        Innovation idea = readable(innovationId);
        if (idea.getStatus() != fit.iuh.innovation.entity.enums.InnovationStatus.FINAL_APPROVED
                && AiRoundRules.expired(idea.getInnovationRound(), InnovationSchedule.today()))
            throw new MarkerTemplateValidationException(
                    "Đợt đã công bố, sáng kiến chưa được công nhận không còn trong kho đối chiếu nên không kiểm tra lại được.");
        service.request(innovationId);
        return ApiResponse.<Void>builder()
                .message("Đã đưa vào hàng chờ kiểm tra (khoảng 15 giây).")
                .build();
    }

    /**
     * Tác giả kiểm tra bản nháp trước khi nộp: kết quả trả thẳng, không lưu. Không giữ transaction
     * trong lúc chờ AI.
     */
    @PostMapping("/draft")
    public ApiResponse<Map<String, Object>> checkDraft(@PathVariable String innovationId) {
        requireAuthor(innovationId);
        return ApiResponse.<Map<String, Object>>builder()
                .result(
                        service.annotate(
                                innovationId,
                                service.checkDraft(innovationId, access.viewer().getId())))
                .build();
    }

    /**
     * [So sánh] của bản nháp: chỉ với bài đã công nhận hoặc bài của chính mình (bài cùng đợt của
     * người khác chỉ hiện tên). Không tốn phí.
     */
    @PostMapping("/draft/compare/{otherId}")
    public ApiResponse<Map<String, Object>> compareDraft(
            @PathVariable String innovationId, @PathVariable String otherId) {
        requireAuthor(innovationId);
        requireEnabled();
        if (!service.draftComparable(otherId))
            throw new MarkerTemplateValidationException(SAME_ROUND_HIDDEN);
        return ApiResponse.<Map<String, Object>>builder()
                .result(callAi(() -> ai.compareDraft(service.draftPayload(innovationId), otherId)))
                .build();
    }

    static final String SAME_ROUND_HIDDEN =
            "Sáng kiến cùng đợt chưa được công nhận nên không xem được nội dung.";

    /**
     * [So sánh]: hai bên theo phần + đoạn trùng nguyên văn. Không tốn phí. Chỉ khi ứng viên
     * canCompare (xem annotate).
     */
    @GetMapping("/compare/{otherId}")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, Object>> compare(
            @PathVariable String innovationId, @PathVariable String otherId) {
        Map<String, Object> candidate = requireCandidate(innovationId, otherId);
        if (!Boolean.TRUE.equals(candidate.get("canCompare")))
            throw new MarkerTemplateValidationException(SAME_ROUND_HIDDEN);
        return ApiResponse.<Map<String, Object>>builder()
                .result(callAi(() -> ai.compare(innovationId, otherId)))
                .build();
    }

    private void requireEnabled() {
        if (!ai.enabled())
            throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
    }

    private void requireAuthor(String innovationId) {
        Innovation idea =
                innovations
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        if (!Objects.equals(idea.getCreatedBy(), access.viewer().getPersonalId()))
            throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    private Innovation readable(String id) {
        Innovation idea =
                innovations
                        .findById(id)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        access.requireRead(idea);
        return idea;
    }

    /**
     * Chỉ so với sáng kiến đang hiện trong kết quả (đã lọc theo trạng thái hiện tại) — không dùng
     * để đọc sáng kiến tuỳ ý.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> requireCandidate(String innovationId, String otherId) {
        readable(innovationId);
        requireEnabled();
        var c = checks.findById(innovationId).orElse(null);
        Map<String, Object> result =
                c == null || c.getResultJson() == null
                        ? Map.of()
                        : service.annotate(
                                innovationId,
                                json.readValue(
                                        c.getResultJson(),
                                        new TypeReference<Map<String, Object>>() {}));
        if (!(result.get("candidates") instanceof List<?> list))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        return list.stream()
                .filter(x -> x instanceof Map<?, ?> m && otherId.equals(m.get("documentId")))
                .map(x -> (Map<String, Object>) x)
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    private static Map<String, Object> callAi(Supplier<Map<String, Object>> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new MarkerTemplateValidationException("Hết hạn mức AI, vui lòng thử lại sau.");
        } catch (HttpClientErrorException.NotFound e) {
            throw new MarkerTemplateValidationException(
                    "Sáng kiến không còn trong kho đối chiếu của AI (chưa đồng bộ, hoặc đợt đã công bố).");
        } catch (RestClientException e) {
            throw new MarkerTemplateValidationException(
                    "AI tạm thời không phản hồi, vui lòng thử lại sau.");
        }
    }
}
