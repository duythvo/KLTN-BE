package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/innovation-rounds")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class InnovationRoundController {

    InnovationRoundService innovationRoundService;

    @GetMapping("/{id}/operation-window")
    public ApiResponse<fit.iuh.innovation.dto.response.InnovationOperationWindowResponse> getOperationWindow(@PathVariable String id) {
        return ApiResponse.<fit.iuh.innovation.dto.response.InnovationOperationWindowResponse>builder()
                .result(innovationRoundService.getOperationWindow(id)).build();
    }

    @GetMapping
    ApiResponse<PageResponse<InnovationRoundResponse>> getAll(@RequestParam(required = false) String keyword,
                                                              @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String year,
                                      @RequestParam(required = false) Boolean active,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "10") int size){
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<InnovationRoundResponse>>builder()
            .result(innovationRoundService.getAll(keyword, status, year, active, pageable))
                .build();
    }

    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<InnovationRoundCreationResponse> createInnovationRound(@RequestBody InnovationRoundCreationRequest request){
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.createInnovationRound(request))
                .build();
    }

    @GetMapping("/{id}")
    ApiResponse<InnovationRoundCreationResponse> getInnovationRoundById(@PathVariable String id){
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.getInnovationRoundDetail(id))
                .build();
    }

    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    ApiResponse<InnovationRoundCreationResponse> updateInnovationRound(
            @PathVariable String id,
            @RequestBody InnovationRoundCreationRequest request) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.updateInnovationRound(id, request))
                .build();
    }

    @PatchMapping("/{id}/activate")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<InnovationRoundCreationResponse> activateInnovationRound(@PathVariable String id) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.activateInnovationRound(id)).build();
    }

    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    ApiResponse<Void> deleteInnovationRound(@PathVariable String id) {
        innovationRoundService.deleteInnovationRound(id);
        return ApiResponse.<Void>builder().message("Đã xóa đợt sáng kiến thành công").build();
    }
}
