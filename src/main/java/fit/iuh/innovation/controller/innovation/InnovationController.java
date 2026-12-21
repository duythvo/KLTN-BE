package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.service.innovation.InnovationService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

/**
 * REST API {@code /api/innovations}: hồ sơ sáng kiến của tác giả, danh sách cấp Khoa / Trường,
 * thống kê.
 */
@RestController
@RequestMapping("/api/innovations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class InnovationController {
    InnovationService innovationService;
    fit.iuh.innovation.service.innovation.InnovationReviewService reviewService;
    fit.iuh.innovation.service.form.support.InnovationDocumentRefresher documentRefresher;

    @GetMapping("/review-progress")
    public ApiResponse<
                    java.util.List<
                            fit.iuh.innovation.service.innovation.InnovationReviewService.Progress>>
            reviewProgress(@RequestParam java.util.List<String> ids) {
        return ApiResponse
                .<java.util.List<
                                fit.iuh.innovation.service.innovation.InnovationReviewService
                                        .Progress>>
                        builder()
                .result(reviewService.progress(ids))
                .build();
    }

    @GetMapping("/{innovationId}/reviews")
    public ApiResponse<
                    java.util.List<
                            fit.iuh.innovation.service.innovation.InnovationReviewService.Group>>
            reviews(@PathVariable String innovationId) {
        return ApiResponse
                .<java.util.List<
                                fit.iuh.innovation.service.innovation.InnovationReviewService
                                        .Group>>
                        builder()
                .result(reviewService.reviews(innovationId))
                .build();
    }

    fit.iuh.innovation.service.innovation.DashboardStatisticsService dashboard;
    fit.iuh.innovation.service.innovation.SchoolInnovationDecisionService schoolDecisions;
    fit.iuh.shared.repository.user.UserRepository userRepository;

    public record CoauthorOption(
            String id, String fullName, String personalId, String departmentName) {}

    @GetMapping("/coauthor-options")
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
    public ApiResponse<java.util.List<CoauthorOption>> coauthorOptions(
            @RequestParam(defaultValue = "") String keyword) {
        String term = keyword.trim();
        if (term.length() > 100)
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Từ khóa quá dài.");
        return ApiResponse.<java.util.List<CoauthorOption>>builder()
                .result(
                        userRepository.findCoauthorOptions(term, PageRequest.of(0, 20)).stream()
                                .map(
                                        u ->
                                                new CoauthorOption(
                                                        u.getId(),
                                                        u.getFullName(),
                                                        u.getPersonalId(),
                                                        u.getDepartment() == null
                                                                ? null
                                                                : u.getDepartment()
                                                                        .getDepartmentName()))
                                .toList())
                .build();
    }

    @PostMapping
    public ApiResponse<InnovationResponse> createInnovation(
            @RequestBody @Valid InnovationCreateRequest request) {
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
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String scoreType) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(
                        innovationService.getMyInnovations(
                                pageable, status, keyword, roundId, scoreType))
                .build();
    }

    @GetMapping("/department")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    public ApiResponse<PageResponse<InnovationResponse>> getDepartmentInnovations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String stage) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(
                        stage == null || stage.isBlank()
                                ? innovationService.getDepartmentInnovations(
                                        pageable, roundId, status, keyword)
                                : innovationService.getStageInnovations(
                                        fit.iuh.innovation.service.innovation.InnovationListStage
                                                .Scope.FACULTY,
                                        stage,
                                        pageable,
                                        null,
                                        roundId,
                                        status,
                                        keyword))
                .build();
    }

    @GetMapping("/department/stage-counts")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    public ApiResponse<java.util.Map<String, Long>> departmentStageCounts(
            @RequestParam(required = false) String roundId) {
        return ApiResponse.<java.util.Map<String, Long>>builder()
                .result(
                        innovationService.getStageCounts(
                                fit.iuh.innovation.service.innovation.InnovationListStage.Scope
                                        .FACULTY,
                                null,
                                roundId))
                .build();
    }

    @GetMapping("/all")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<PageResponse<InnovationResponse>> getAllInnovations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String stage) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(
                        stage == null || stage.isBlank()
                                ? innovationService.getAllInnovations(
                                        pageable, departmentId, roundId, status, keyword)
                                : innovationService.getStageInnovations(
                                        fit.iuh.innovation.service.innovation.InnovationListStage
                                                .Scope.SCHOOL,
                                        stage,
                                        pageable,
                                        departmentId,
                                        roundId,
                                        status,
                                        keyword))
                .build();
    }

    @GetMapping("/all/stage-counts")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<java.util.Map<String, Long>> schoolStageCounts(
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String roundId) {
        return ApiResponse.<java.util.Map<String, Long>>builder()
                .result(
                        innovationService.getStageCounts(
                                fit.iuh.innovation.service.innovation.InnovationListStage.Scope
                                        .SCHOOL,
                                departmentId,
                                roundId))
                .build();
    }

    @GetMapping("/school-pending")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<PageResponse<InnovationResponse>> schoolPending(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(
                        schoolDecisions.pending(
                                roundId,
                                departmentId,
                                keyword,
                                PageRequest.of(
                                        Math.max(0, page), Math.min(100, Math.max(1, size)))))
                .build();
    }

    @PostMapping("/{innovationId}/school-decision")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<InnovationResponse> schoolDecision(
            @PathVariable String innovationId,
            @RequestBody @Valid
                    fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest request) {
        return ApiResponse.<InnovationResponse>builder()
                .result(schoolDecisions.decide(innovationId, request))
                .build();
    }

    @GetMapping("/{innovationId}")
    public ApiResponse<InnovationResponse> getInnovation(@PathVariable String innovationId) {
        return ApiResponse.<InnovationResponse>builder()
                .result(innovationService.getInnovationById(innovationId))
                .build();
    }

    @GetMapping("/editable-submitted")
    public ApiResponse<java.util.Set<String>> editableSubmitted() {
        return ApiResponse.<java.util.Set<String>>builder()
                .result(innovationService.editableSubmittedIds())
                .build();
    }

    @GetMapping("/{innovationId}/editable")
    public ApiResponse<Boolean> canEdit(@PathVariable String innovationId) {
        return ApiResponse.<Boolean>builder()
                .result(innovationService.canEdit(innovationId))
                .build();
    }

    @PutMapping("/{innovationId}")
    public ApiResponse<InnovationResponse> updateInnovation(
            @PathVariable String innovationId,
            @RequestBody @Valid InnovationCreateRequest request) {
        InnovationResponse updated = innovationService.updateInnovation(innovationId, request);
        // đổi đồng tác giả → tạo lại file biểu mẫu đã điền (chỉ khi hồ sơ còn sửa được)
        if (innovationService.canEdit(innovationId))
            documentRefresher.refreshIfAuthorsChanged(innovationId);
        return ApiResponse.<InnovationResponse>builder().result(updated).build();
    }

    @GetMapping("/statistics")
    public ApiResponse<fit.iuh.innovation.dto.response.innovation.DashboardStatisticsResponse>
            getStatistics(
                    @RequestParam(required = false) String roundId,
                    @RequestParam(required = false) String departmentId,
                    @RequestParam(required = false) String scope) {
        return ApiResponse
                .<fit.iuh.innovation.dto.response.innovation.DashboardStatisticsResponse>builder()
                .result(dashboard.statistics(roundId, departmentId, scope))
                .build();
    }

    @GetMapping("/statistics/records")
    public ApiResponse<PageResponse<InnovationResponse>> statisticsRecords(
            @RequestParam String stage,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<PageResponse<InnovationResponse>>builder()
                .result(
                        dashboard.records(
                                roundId,
                                departmentId,
                                scope,
                                stage,
                                keyword,
                                PageRequest.of(
                                        Math.max(0, page), Math.min(100, Math.max(1, size)))))
                .build();
    }

    @GetMapping("/check-active-round")
    public ApiResponse<InnovationRoundResponse> checkInnovationRound() {
        return ApiResponse.<InnovationRoundResponse>builder()
                .result(innovationService.checkInnovationRound())
                .build();
    }

    @GetMapping("/accepting-rounds")
    public ApiResponse<java.util.List<InnovationRoundResponse>> acceptingRounds() {
        return ApiResponse.<java.util.List<InnovationRoundResponse>>builder()
                .result(innovationService.getAcceptingRounds())
                .build();
    }

    @DeleteMapping("/{innovationId}")
    public ApiResponse<Void> deleteInnovation(@PathVariable String innovationId) {
        innovationService.deleteInnovation(innovationId);
        return ApiResponse.<Void>builder().message("Đã xóa sáng kiến thành công").build();
    }
}
