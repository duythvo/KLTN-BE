package fit.iuh.controller.innovation;

import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.dto.response.ApiResponse;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.InnovationResponse;
import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.service.innovation.InnovationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/innovations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class InnovationController {
    InnovationService innovationService;

    @PostMapping
    public ApiResponse<InnovationResponse> createInnovation(@RequestBody @Valid InnovationCreateRequest request) {
        return ApiResponse.<InnovationResponse>builder()
                .result(innovationService.createInnovation(request))
                .build();
    }

    @PostMapping("/{innovationId}/submit")
    public ApiResponse<InnovationResponse> submitInnovation(@PathVariable String innovationId) {
        return ApiResponse.<InnovationResponse>builder()
                .result(innovationService.submitInnovation(innovationId))
                .build();
    }

    @GetMapping
    public ApiResponse<PageResponse<InnovationResponse>> getMyInnovations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(innovationService.getMyInnovations(pageable, status, keyword))
                .build();
    }

    @GetMapping("/{innovationId}")
    public ApiResponse<InnovationResponse> getInnovation(@PathVariable String innovationId) {
        return ApiResponse.<InnovationResponse>builder()
                .result(innovationService.getInnovationById(innovationId))
                .build();
    }

    @PutMapping("/{innovationId}")
    public ApiResponse<InnovationResponse> updateInnovation(@PathVariable String innovationId,
                                                            @RequestBody @Valid InnovationCreateRequest request) {
        return ApiResponse.<InnovationResponse>builder()
                .result(innovationService.updateInnovation(innovationId, request))
                .build();
    }

    @GetMapping("/statistics")
    public ApiResponse<InnovationStatisticsResponse> getStatistics() {
        return ApiResponse.<InnovationStatisticsResponse>builder()
                .result(innovationService.getStatistics())
                .build();
    }

    @GetMapping("/check-active-round")
    public ApiResponse<InnovationRoundResponse> checkInnovationRound(){
        return ApiResponse.<InnovationRoundResponse>builder()
                .result(innovationService.checkInnovationRound())
                .build();
    }

    @DeleteMapping("/{innovationId}")
    public ApiResponse<Void> deleteInnovation(@PathVariable String innovationId) {
        innovationService.deleteInnovation(innovationId);
        return ApiResponse.<Void>builder()
                .message("Đã xóa sáng kiến thành công")
                .build();
    }
}
