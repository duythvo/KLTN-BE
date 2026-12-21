package fit.iuh.innovation.controller.council;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.council.CouncilService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * REST API {@code /api/councils}: lập và quản lý hội đồng, phân công sáng kiến, chấm điểm, xử lý
 * phiếu lệch, chia nhiều hội đồng.
 */
@RestController
@RequestMapping("/api/councils")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Council & Assignment API",
        description =
                "APIs quản lý Hội đồng thẩm định và Phân công Sáng kiến (Cấp Khoa & Cấp Trường)")
@SecurityRequirement(name = "bearer-key")
public class CouncilController {
    CouncilService councilService;
    fit.iuh.innovation.service.council.SchoolVotingService schoolVoting;

    @GetMapping("/{councilId}/innovations/{innovationId}/vote-summary")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<SchoolVoteSummary> voteSummary(
            @PathVariable String councilId, @PathVariable String innovationId) {
        return ApiResponse.<SchoolVoteSummary>builder()
                .result(schoolVoting.summary(councilId, innovationId))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/vote")
    @PreAuthorize("@councilAccess.isMember(#councilId)")
    public ApiResponse<SchoolVoteSummary> vote(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @RequestBody @jakarta.validation.Valid
                    fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest request) {
        return ApiResponse.<SchoolVoteSummary>builder()
                .result(schoolVoting.vote(councilId, innovationId, request))
                .build();
    }

    @PostMapping("/department")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Thành lập Hội đồng thẩm định cấp Khoa",
            description =
                    "Tạo mới Hội đồng thẩm định Cấp Khoa với tối thiểu 3 thành viên (Chủ tịch, Thư ký, Ủy viên).")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Tạo thành công hội đồng cấp Khoa"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "Dữ liệu không hợp lệ hoặc không đủ số lượng thành viên"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "Không có quyền thực hiện")
    })
    public ApiResponse<CouncilResponse> createDepartmentCouncil(
            @RequestBody @Valid CouncilCreateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.createDepartmentCouncil(request))
                .build();
    }

    @PostMapping("/university")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(
            summary = "Thành lập Hội đồng thẩm định cấp Trường",
            description = "Tạo mới Hội đồng thẩm định Cấp Trường với tối thiểu 3 thành viên.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Tạo thành công hội đồng cấp Trường"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "Dữ liệu không hợp lệ"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "403",
                description = "Không có quyền thực hiện")
    })
    public ApiResponse<CouncilResponse> createSchoolCouncil(
            @RequestBody @Valid CouncilCreateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.createSchoolCouncil(request))
                .build();
    }

    @PutMapping("/{councilId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Cập nhật thông tin Hội đồng",
            description = "Cập nhật tên, thời gian kết thúc hoặc trạng thái của Hội đồng.")
    public ApiResponse<CouncilResponse> updateCouncil(
            @PathVariable String councilId, @RequestBody @Valid CouncilUpdateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.updateCouncil(councilId, request))
                .build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Danh sách Hội đồng thẩm định",
            description =
                    "Tra cứu danh sách Hội đồng phân trang có lọc theo cấp, khoa, đợt, trạng thái và từ khóa.")
    public ApiResponse<PageResponse<CouncilResponse>> getCouncils(
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = buildPageable(page, size);
        return ApiResponse.<PageResponse<CouncilResponse>>builder()
                .result(
                        councilService.getCouncils(
                                level, departmentId, roundId, status, keyword, active, pageable))
                .build();
    }

    @GetMapping("/my-councils")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Danh sách Hội đồng của tôi",
            description =
                    "Lấy danh sách các Hội đồng thẩm định mà người dùng hiện tại được phân công là thành viên.")
    public ApiResponse<PageResponse<CouncilResponse>> getMyCouncils(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) ReviewCouncilLevelEnum level,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) fit.iuh.innovation.entity.enums.CouncilStatus status) {
        Pageable pageable = buildPageable(page, size);
        return ApiResponse.<PageResponse<CouncilResponse>>builder()
                .result(councilService.getMyCouncils(pageable, roundId, level, keyword, status))
                .build();
    }

    @GetMapping("/{councilId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Xem chi tiết Hội đồng",
            description = "Lấy chi tiết Hội đồng kèm danh sách thành viên và thông tin liên quan.")
    public ApiResponse<CouncilResponse> getCouncil(@PathVariable String councilId) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.getCouncil(councilId))
                .build();
    }

    @PostMapping("/{councilId}/members")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Thêm Thành viên vào Hội đồng",
            description = "Gán thêm thành viên với vai trò xác định vào Hội đồng.")
    public ApiResponse<CouncilResponse> addMember(
            @PathVariable String councilId,
            @RequestBody @Valid CouncilMemberCreateRequest request) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.addMember(councilId, request))
                .build();
    }

    @DeleteMapping("/{councilId}/members/{userId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Xóa Thành viên khỏi Hội đồng",
            description = "Gỡ bỏ một thành viên ra khỏi Hội đồng thẩm định.")
    public ApiResponse<CouncilResponse> removeMember(
            @PathVariable String councilId, @PathVariable String userId) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.removeMember(councilId, userId))
                .build();
    }

    @GetMapping("/{councilId}/assignable-innovations")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Sáng kiến chọn được vào hội đồng",
            description =
                    "Sáng kiến chưa thuộc hội đồng nào cùng cấp trong đợt; kèm số thành viên là tác giả (chỉ cảnh báo).")
    public ApiResponse<
                    List<fit.iuh.innovation.service.council.CouncilDistributionService.Assignable>>
            assignableInnovations(@PathVariable String councilId) {
        return ApiResponse
                .<List<fit.iuh.innovation.service.council.CouncilDistributionService.Assignable>>
                        builder()
                .result(councilService.assignableInnovations(councilId))
                .build();
    }

    @PostMapping("/{councilId}/innovations/assign")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Phân công Sáng kiến vào Hội đồng",
            description =
                    "Gán danh sách Sáng kiến vào Hội đồng thẩm định; tác giả ngồi trong hội đồng chỉ được cảnh báo (authorMembers), không chặn. Tự động chuyển trạng thái Sáng kiến.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Phân công thành công sáng kiến"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description =
                        "Vi phạm ràng buộc xung đột lợi ích hoặc trạng thái sáng kiến không hợp lệ"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "404",
                description = "Hội đồng hoặc sáng kiến không tồn tại")
    })
    public ApiResponse<List<CouncilInnovationResponse>> assignInnovations(
            @PathVariable String councilId,
            @RequestBody @Valid CouncilAssignInnovationRequest request) {
        return ApiResponse.<List<CouncilInnovationResponse>>builder()
                .result(councilService.assignInnovationsToCouncil(councilId, request))
                .build();
    }

    @DeleteMapping("/{councilId}/innovations/{innovationId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Hủy phân công Sáng kiến khỏi Hội đồng",
            description = "Gỡ bỏ phân công sáng kiến ra khỏi Hội đồng.")
    public ApiResponse<Void> removeInnovationAssignment(
            @PathVariable String councilId, @PathVariable String innovationId) {
        councilService.removeInnovationFromCouncil(councilId, innovationId);
        return ApiResponse.<Void>builder().message("Hủy phân công sáng kiến thành công").build();
    }

    @GetMapping("/{councilId}/innovations")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Danh sách Sáng kiến đã phân công",
            description =
                    "Lấy danh sách phân trang các Sáng kiến đã được giao cho Hội đồng này thẩm định.")
    public ApiResponse<PageResponse<CouncilInnovationResponse>> getCouncilInnovations(
            @PathVariable String councilId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false)
                    java.util.List<fit.iuh.innovation.entity.enums.InnovationStatus> status) {
        Pageable pageable = buildPageable(page, size);
        return ApiResponse.<PageResponse<CouncilInnovationResponse>>builder()
                .result(councilService.getCouncilInnovations(councilId, pageable, keyword, status))
                .build();
    }

    @GetMapping("/results-summary")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Kết quả các hội đồng đã đóng",
            description =
                    "Số liệu từng hội đồng và bảng xếp hạng sáng kiến theo điểm, lọc theo cấp / đợt / khoa.")
    public ApiResponse<fit.iuh.innovation.dto.response.council.CouncilResultsSummary.Paged>
            resultsSummary(
                    @RequestParam String level,
                    @RequestParam(required = false) String roundId,
                    @RequestParam(required = false) String departmentId,
                    @RequestParam(required = false) String keyword,
                    @RequestParam(required = false) String result,
                    @RequestParam(defaultValue = "0") int page,
                    @RequestParam(defaultValue = "10") int size) {
        return ApiResponse
                .<fit.iuh.innovation.dto.response.council.CouncilResultsSummary.Paged>builder()
                .result(
                        councilService
                                .resultsSummary(level, roundId, departmentId, keyword, result)
                                .page(page, size))
                .build();
    }

    @GetMapping("/{councilId}/results")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Tổng hợp Kết quả Chấm điểm của Hội đồng",
            description =
                    "Tổng hợp kết quả đánh giá, điểm trung bình và số lượt chấm cho từng sáng kiến trong Hội đồng.")
    public ApiResponse<List<CouncilResultResponse>> getCouncilResults(
            @PathVariable String councilId) {
        return ApiResponse.<List<CouncilResultResponse>>builder()
                .result(councilService.getCouncilResults(councilId))
                .build();
    }

    @GetMapping("/{councilId}/innovations/{innovationId}/scoring-context")
    @PreAuthorize("@councilAccess.isMember(#councilId)")
    public ApiResponse<CouncilScoringContext> getScoringContext(
            @PathVariable String councilId, @PathVariable String innovationId) {
        return ApiResponse.<CouncilScoringContext>builder()
                .result(councilService.getScoringContext(councilId, innovationId))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/scores")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Nhập điểm và Nhận xét Sáng kiến",
            description =
                    "Thành viên Hội đồng thực hiện chấm điểm và nhận xét cho Sáng kiến được phân công.")
    public ApiResponse<CouncilScoreResponse> scoreInnovation(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @RequestBody @Valid CouncilScoreRequest request) {
        return ApiResponse.<CouncilScoreResponse>builder()
                .result(councilService.scoreInnovation(councilId, innovationId, request))
                .build();
    }

    @PutMapping("/{councilId}/innovations/{innovationId}/scores/{scoreId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Sửa phiếu chấm điểm",
            description =
                    "Thành viên hội đồng sửa phiếu chấm của chính mình (trước khi hội đồng kết thúc).")
    public ApiResponse<CouncilScoreResponse> updateScore(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @PathVariable String scoreId,
            @RequestBody @Valid CouncilScoreRequest request) {
        return ApiResponse.<CouncilScoreResponse>builder()
                .result(councilService.updateScore(councilId, innovationId, scoreId, request))
                .build();
    }

    @DeleteMapping("/{councilId}/innovations/{innovationId}/scores/{scoreId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Xóa phiếu chấm điểm",
            description =
                    "Chủ phiếu được xóa phiếu của mình; Thư ký/Chủ tịch hội đồng được xóa phiếu của thành viên khác.")
    public ApiResponse<Void> deleteScore(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @PathVariable String scoreId) {
        councilService.deleteScore(councilId, innovationId, scoreId);
        return ApiResponse.<Void>builder().message("Xóa phiếu chấm điểm thành công").build();
    }

    @GetMapping("/{councilId}/innovations/{innovationId}/scores")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isMember(#councilId)")
    @Operation(
            summary = "Danh sách phiếu chấm của 1 sáng kiến",
            description =
                    "Lấy toàn bộ phiếu chấm điểm mà các thành viên hội đồng đã nhập cho sáng kiến này.")
    public ApiResponse<List<CouncilScoreResponse>> getInnovationScores(
            @PathVariable String councilId, @PathVariable String innovationId) {
        return ApiResponse.<List<CouncilScoreResponse>>builder()
                .result(councilService.getInnovationScores(councilId, innovationId))
                .build();
    }

    public record DeviationDecision(
            @jakarta.validation.constraints.NotBlank(message = "Vui lòng nhập lý do")
                    String reason) {}

    @GetMapping("/{councilId}/deviations")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Phiếu chấm lệch",
            description =
                    "Phiếu có tổng điểm (hoặc điểm một tiêu chí) lệch khỏi trung vị phiếu của cả hội đồng quá ngưỡng của bộ quy tắc, kèm độ lệch hệ thống của từng thành viên.")
    public ApiResponse<CouncilDeviationResponse> deviations(@PathVariable String councilId) {
        return ApiResponse.<CouncilDeviationResponse>builder()
                .result(councilService.getDeviations(councilId))
                .build();
    }

    @PostMapping("/{councilId}/scores/{scoreId}/request-rescore")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Yêu cầu chấm lại phiếu lệch",
            description = "Bắt buộc lý do; thành viên nhận thông báo và sửa phiếu.")
    public ApiResponse<CouncilScoreResponse> requestRescore(
            @PathVariable String councilId,
            @PathVariable String scoreId,
            @RequestBody @Valid DeviationDecision request) {
        return ApiResponse.<CouncilScoreResponse>builder()
                .result(councilService.requestRescore(councilId, scoreId, request.reason()))
                .build();
    }

    @PostMapping("/{councilId}/scores/{scoreId}/accept-deviation")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Chấp nhận phiếu lệch",
            description = "Bắt buộc lý do; ghi nhật ký quản trị.")
    public ApiResponse<CouncilScoreResponse> acceptDeviation(
            @PathVariable String councilId,
            @PathVariable String scoreId,
            @RequestBody @Valid DeviationDecision request) {
        return ApiResponse.<CouncilScoreResponse>builder()
                .result(councilService.acceptDeviation(councilId, scoreId, request.reason()))
                .build();
    }

    @PostMapping("/plan")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Đề xuất chia hội đồng",
            description =
                    "Chia giảng viên (đều số người, trộn khoa) và sáng kiến (đều số bài, tránh tác giả, cấp Trường ưu tiên tránh cùng khoa) thành nhiều hội đồng. Không ghi dữ liệu.")
    public ApiResponse<fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanResponse> plan(
            @RequestBody @Valid
                    fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanRequest request) {
        return ApiResponse
                .<fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanResponse>builder()
                .result(councilService.planCouncils(request))
                .build();
    }

    @PostMapping("/batch")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Tạo nhiều hội đồng theo phương án",
            description = "Tạo trong một giao dịch; lỗi ở bất kỳ hội đồng nào sẽ huỷ toàn bộ.")
    public ApiResponse<List<CouncilResponse>> createBatch(
            @RequestBody @Valid
                    fit.iuh.innovation.dto.request.council.CouncilPlanning.BatchRequest request) {
        return ApiResponse.<List<CouncilResponse>>builder()
                .result(councilService.createCouncils(request))
                .build();
    }

    @PostMapping("/distribute")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Phân bổ sáng kiến đều vào các hội đồng",
            description = "Gán sáng kiến đang chờ; rebalance=true xếp lại cả các bài chưa ai chấm.")
    public ApiResponse<fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeResponse>
            distribute(
                    @RequestBody @Valid
                            fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeRequest
                                    request) {
        return ApiResponse
                .<fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeResponse>
                        builder()
                .result(councilService.distributeInnovations(request))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/move")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Chuyển sáng kiến sang hội đồng khác",
            description =
                    "Chỉ bài chưa ai chấm; hội đồng nhận cùng cấp / đợt (/ khoa) và đủ ≥ 3 người chấm hợp lệ.")
    public ApiResponse<CouncilResponse> moveInnovation(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @RequestBody java.util.Map<String, String> body) {
        return ApiResponse.<CouncilResponse>builder()
                .result(
                        councilService.moveInnovation(
                                councilId, innovationId, body.get("targetCouncilId")))
                .build();
    }

    @PostMapping("/{councilId}/complete")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Kết thúc hội đồng",
            description =
                    "Chuyển hội đồng sang trạng thái đã kết thúc khi mọi sáng kiến đều đã được tất cả thành viên chấm điểm.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Kết thúc hội đồng thành công"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "Chưa đủ lượt chấm điểm hoặc trạng thái không hợp lệ")
    })
    public ApiResponse<CouncilResponse> completeCouncil(@PathVariable String councilId) {
        return ApiResponse.<CouncilResponse>builder()
                .result(councilService.completeCouncil(councilId))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/decision")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Xác nhận kết quả sáng kiến",
            description =
                    "Sau khi hội đồng kết thúc, hệ thống xác định thông qua khi điểm trung bình các phiếu đã chấm từ 80 trở lên; quyết định gửi từ phía người dùng không thay đổi kết quả này.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Ra quyết định thành công"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "Hội đồng chưa kết thúc hoặc sáng kiến đã được quyết định")
    })
    public ApiResponse<CouncilDecisionResponse> decideInnovation(
            @PathVariable String councilId,
            @PathVariable String innovationId,
            @RequestBody @Valid CouncilDecisionRequest request) {
        return ApiResponse.<CouncilDecisionResponse>builder()
                .result(councilService.decideInnovation(councilId, innovationId, request))
                .build();
    }

    @PostMapping("/{councilId}/innovations/{innovationId}/publish")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(summary = "Công bố sáng kiến đã thông qua hội đồng Trường")
    public ApiResponse<CouncilDecisionResponse> publishInnovation(
            @PathVariable String councilId, @PathVariable String innovationId) {
        return ApiResponse.<CouncilDecisionResponse>builder()
                .result(councilService.publishInnovation(councilId, innovationId))
                .build();
    }

    @DeleteMapping("/{councilId}")
    @PreAuthorize(
            "hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','QUAN_TRI_VIEN_QLKH_HTQT') or @councilAccess.isChair(#councilId)")
    @Operation(
            summary = "Hủy hội đồng (soft delete)",
            description =
                    "Chuyển hội đồng sang trạng thái CANCELLED. Toàn bộ thành viên, phân công và phiếu chấm được GIỮ NGUYÊN để đối chiếu lịch sử.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "200",
                description = "Hủy hội đồng thành công (dữ liệu được giữ lại)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
                responseCode = "400",
                description = "Hội đồng đã kết thúc hoặc đã bị hủy trước đó")
    })
    public ApiResponse<CouncilResponse> deleteCouncil(@PathVariable String councilId) {
        return ApiResponse.<CouncilResponse>builder()
                .message("Hội đồng đã được hủy, dữ liệu thành viên và điểm chấm được giữ nguyên")
                .result(councilService.deleteCouncil(councilId))
                .build();
    }

    private Pageable buildPageable(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageRequest.of(safePage, safeSize);
    }
}
