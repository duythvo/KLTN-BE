package fit.iuh.innovation.ai;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.function.Supplier;

/** Trang "Rà soát trùng" (QLKH / ADMIN): đồng bộ kho, rà soát cả đợt, so sánh / giải thích một cặp bất kỳ, chi phí tháng. */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
public class AiAdminController {
    private final AiClient ai;

    @PostMapping("/sync")
    public ApiResponse<Map<String, Object>> sync(@RequestParam(defaultValue = "false") boolean force) { return ok(() -> ai.syncRun(force)); }

    @GetMapping("/sync")
    public ApiResponse<Map<String, Object>> syncStatus() { return ok(ai::syncStatus); }

    @PostMapping("/scans")
    public ApiResponse<Map<String, Object>> scan(@RequestParam String roundId) { return ok(() -> ai.scanStart(roundId)); }

    /** null: đợt chưa được rà soát. */
    @GetMapping("/scans/latest")
    public ApiResponse<Map<String, Object>> latestScan(@RequestParam String roundId) {
        try {
            return ok(() -> ai.scanLatest(roundId));
        } catch (NotFound e) {
            return ApiResponse.<Map<String, Object>>builder().build();
        }
    }

    @GetMapping("/usage")
    public ApiResponse<Map<String, Object>> usage() { return ok(ai::usage); }

    @GetMapping("/pairs/compare")
    public ApiResponse<Map<String, Object>> compare(@RequestParam String a, @RequestParam String b) { return ok(() -> ai.compare(a, b)); }

    /** Lời giải thích đã lưu (không gọi LLM). */
    @GetMapping("/pairs/explanation")
    public ApiResponse<Map<String, Object>> cachedExplanation(@RequestParam String a, @RequestParam String b) { return ok(() -> ai.cachedExplanation(a, b, false)); }

    @PostMapping("/pairs/explain")
    public ApiResponse<Map<String, Object>> explain(@RequestParam String a, @RequestParam String b) { return ok(() -> ai.explain(a, b, false)); }

    private static class NotFound extends MarkerTemplateValidationException {
        NotFound() { super("Sáng kiến không còn trong kho đối chiếu của AI (chưa đồng bộ, hoặc đợt đã công bố quá 30 ngày)."); }
    }

    private ApiResponse<Map<String, Object>> ok(Supplier<Map<String, Object>> call) {
        if (!ai.enabled()) throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
        try {
            return ApiResponse.<Map<String, Object>>builder().result(call.get()).build();
        } catch (HttpClientErrorException.Conflict e) {
            throw new MarkerTemplateValidationException("Đang chạy, vui lòng chờ lượt hiện tại xong.");
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new MarkerTemplateValidationException("Hết hạn mức AI, vui lòng thử lại sau.");
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFound();
        } catch (RestClientException e) {
            throw new MarkerTemplateValidationException("AI tạm thời không phản hồi, vui lòng thử lại sau.");
        }
    }
}
