package fit.iuh.innovation.ai;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.Map;

/** Đồng bộ kho đối chiếu của AI bằng tay (QLKH / ADMIN). */
@RestController
@RequestMapping("/api/ai/sync")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
public class AiSyncController {
    private final AiClient ai;

    @PostMapping
    public ApiResponse<Map<String, Object>> run() {
        return ApiResponse.<Map<String, Object>>builder().result(call(true)).build();
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.<Map<String, Object>>builder().result(call(false)).build();
    }

    private Map<String, Object> call(boolean run) {
        if (!ai.enabled()) throw new MarkerTemplateValidationException("Chức năng AI kiểm tra trùng đang tắt.");
        try {
            return run ? ai.syncRun() : ai.syncStatus();
        } catch (HttpClientErrorException.Conflict e) {
            throw new MarkerTemplateValidationException("Đang đồng bộ, vui lòng chờ lượt hiện tại xong.");
        } catch (RestClientException e) {
            throw new MarkerTemplateValidationException("AI tạm thời không phản hồi, vui lòng thử lại sau.");
        }
    }
}
