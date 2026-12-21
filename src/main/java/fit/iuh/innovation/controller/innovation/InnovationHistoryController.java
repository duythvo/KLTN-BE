package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.InnovationHistoryService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Các mốc chuyển giai đoạn của một sáng kiến (lịch sử hồ sơ). */
@RestController
@RequestMapping("/api/innovations/{innovationId}/history")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
public class InnovationHistoryController {
    private final InnovationHistoryService service;

    @GetMapping
    @Operation(summary = "Lịch sử hồ sơ theo giai đoạn")
    public ApiResponse<List<InnovationHistoryService.HistoryEvent>> history(
            @PathVariable String innovationId) {
        return ApiResponse.<List<InnovationHistoryService.HistoryEvent>>builder()
                .result(service.history(innovationId))
                .build();
    }
}
