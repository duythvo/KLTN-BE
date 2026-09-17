package fit.iuh.controller.council;

import fit.iuh.dto.request.council.CouncilCreateRequest;
import fit.iuh.dto.request.council.CouncilMemberRequest;
import fit.iuh.dto.request.council.CouncilScoreRequest;
import fit.iuh.dto.request.council.CouncilUpdateRequest;
import fit.iuh.dto.response.ApiResponse;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.council.CouncilInnovationResponse;
import fit.iuh.dto.response.council.CouncilResponse;
import fit.iuh.dto.response.council.CouncilResultResponse;
import fit.iuh.dto.response.council.CouncilScoreResponse;
import fit.iuh.service.council.CouncilService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/councils")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class CouncilController {
    CouncilService councilService;

    @PostMapping("/department")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','QUAN_TRI_VIEN_HE_THONG','QUAN_TRI_VIEN_KHOA')")
    public ApiResponse<CouncilResponse> createDepartmentCouncil(@RequestBody @Valid CouncilCreateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.createDepartmentCouncil(request))
                .build();
    }

    @PostMapping("/university")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilResponse> createSchoolCouncil(@RequestBody @Valid CouncilCreateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.createSchoolCouncil(request))
                .build();
    }

    @PutMapping("/{councilId}")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilResponse> updateCouncil(@PathVariable String councilId,
                                                      @RequestBody @Valid CouncilUpdateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.updateCouncil(councilId, request))
                .build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','TV_HOI_DONG','THU_KY','QUAN_TRI_VIEN_QLKH_HTQT','TV_HOI_DONG_TRUONG','CHU_TICH_HD_TRUONG','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<PageResponse<CouncilResponse>> getCouncils(@RequestParam(required = false) String level,
                                                                   @RequestParam(required = false) String departmentId,
                                                                   @RequestParam(required = false) String keyword,
                                                                   @RequestParam(required = false) Boolean active,
                                                                   @RequestParam(defaultValue = "0") int page,
                                                                   @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<CouncilResponse>>builder()
                .result(councilService.getCouncils(level, departmentId, keyword, active, pageable))
                .build();
    }

    @GetMapping("/{councilId}")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','TV_HOI_DONG','THU_KY','QUAN_TRI_VIEN_QLKH_HTQT','TV_HOI_DONG_TRUONG','CHU_TICH_HD_TRUONG','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilResponse> getCouncil(@PathVariable String councilId) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.getCouncil(councilId))
                .build();
    }

    @PostMapping("/{councilId}/members")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilResponse> addMember(@PathVariable String councilId,
                                                  @RequestBody @Valid CouncilMemberRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.addMember(councilId, request))
                .build();
    }

    @DeleteMapping("/{councilId}/members/{userId}")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilResponse> removeMember(@PathVariable String councilId,
                                                    @PathVariable String userId) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.removeMember(councilId, userId))
                .build();
    }

    @GetMapping("/{councilId}/innovations")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','TV_HOI_DONG','THU_KY','QUAN_TRI_VIEN_QLKH_HTQT','TV_HOI_DONG_TRUONG','CHU_TICH_HD_TRUONG','QUAN_TRI_VIEN_HE_THONG')")
        public ApiResponse<PageResponse<CouncilInnovationResponse>> getCouncilInnovations(@PathVariable String councilId,
                                                                                                                                                                          @RequestParam(defaultValue = "0") int page,
                                                                                                                                                                          @RequestParam(defaultValue = "10") int size,
                                                                                                                                                                          @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(page, size);
                return ApiResponse.<PageResponse<CouncilInnovationResponse>>builder()
                .result(councilService.getCouncilInnovations(councilId, pageable, keyword))
                .build();
    }

    @GetMapping("/{councilId}/results")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','TV_HOI_DONG','THU_KY','QUAN_TRI_VIEN_QLKH_HTQT','TV_HOI_DONG_TRUONG','CHU_TICH_HD_TRUONG','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<List<CouncilResultResponse>> getCouncilResults(@PathVariable String councilId) {
        return ApiResponse.<List<CouncilResultResponse>>builder()
                .result(councilService.getCouncilResults(councilId))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/scores")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA','TV_HOI_DONG','THU_KY','QUAN_TRI_VIEN_QLKH_HTQT','TV_HOI_DONG_TRUONG','CHU_TICH_HD_TRUONG','QUAN_TRI_VIEN_HE_THONG')")
    public ApiResponse<CouncilScoreResponse> scoreInnovation(@PathVariable String councilId,
                                                             @PathVariable String innovationId,
                                                             @RequestBody @Valid CouncilScoreRequest request) {
        return ApiResponse.<CouncilScoreResponse>builder()
                .result(councilService.scoreInnovation(councilId, innovationId, request))
                .build();
    }
}