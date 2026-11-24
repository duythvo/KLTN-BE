package fit.iuh.evaluation.template.sign;

import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ees/v1/sign-requests")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
@PreAuthorize("isAuthenticated()")
@Tag(name = "EES - Sign flow", description = "Gửi văn bản điền từ biểu mẫu qua nhiều người ký theo thứ tự")
public class SignFlowController {
    private final SignFlowService service;

    @PostMapping("/plan")
    @Operation(summary = "Các bước ký của mẫu và người ký tìm được (chọn khi có nhiều người)")
    public ApiResponse<List<SignFlowService.PlanStep>> plan(@RequestBody SignFlowService.PlanRequest request) {
        return ApiResponse.<List<SignFlowService.PlanStep>>builder().result(service.plan(request)).build();
    }

    @PostMapping
    @Operation(summary = "Gửi ký: đóng băng nội dung, bước đầu tiên tới lượt")
    public ApiResponse<SignFlowService.RequestView> create(@RequestBody SignFlowService.CreateRequest request) {
        return ApiResponse.<SignFlowService.RequestView>builder().result(service.create(request)).build();
    }

    @GetMapping
    @Operation(summary = "box=waiting (giao cho tôi, mặc định) | mine (tôi lập) | all (Nhà trường)")
    public ApiResponse<List<SignFlowService.RequestView>> list(@RequestParam(defaultValue = "waiting") String box) {
        return ApiResponse.<List<SignFlowService.RequestView>>builder().result(service.list(box)).build();
    }

    @GetMapping("/{id}")
    public ApiResponse<SignFlowService.RequestView> get(@PathVariable String id) {
        return ApiResponse.<SignFlowService.RequestView>builder().result(service.get(id)).build();
    }

    @PostMapping("/{id}/steps/{stepId}/sign")
    @Operation(summary = "Ký ô tới lượt mình (dùng chữ ký trong Hồ sơ cá nhân)")
    public ApiResponse<SignFlowService.RequestView> sign(@PathVariable String id, @PathVariable String stepId,
                                                        @RequestBody(required = false) Map<String, Map<String, Object>> body) {
        return ApiResponse.<SignFlowService.RequestView>builder().result(service.sign(id, stepId, body == null ? null : body.get("values"))).build();
    }

    @PostMapping("/{id}/steps/{stepId}/return")
    @Operation(summary = "Trả lại văn bản cho người lập (bắt buộc lý do)")
    public ApiResponse<SignFlowService.RequestView> giveBack(@PathVariable String id, @PathVariable String stepId, @RequestBody Map<String, String> body) {
        return ApiResponse.<SignFlowService.RequestView>builder().result(service.giveBack(id, stepId, body == null ? null : body.get("reason"))).build();
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<SignFlowService.RequestView> cancel(@PathVariable String id) {
        return ApiResponse.<SignFlowService.RequestView>builder().result(service.cancel(id)).build();
    }

    @GetMapping("/{id}/document")
    @Operation(summary = "File Word hiện tại (kèm chữ ký đã có)")
    public ResponseEntity<byte[]> document(@PathVariable String id) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(service.document(id));
    }
}
