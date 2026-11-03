package fit.iuh.innovation.controller.innovation;
import fit.iuh.shared.entity.Department;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.innovation.service.innovation.InnovationService;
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

    @GetMapping("/department")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<PageResponse<InnovationResponse>> getDepartmentInnovations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(innovationService.getDepartmentInnovations(pageable, roundId, status, keyword))
                .build();
    }

    @GetMapping("/all")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<PageResponse<InnovationResponse>> getAllInnovations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(innovationService.getAllInnovations(pageable, departmentId, roundId, status, keyword))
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
