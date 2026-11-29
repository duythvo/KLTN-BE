package fit.iuh.evaluation.voting.controller;

import fit.iuh.evaluation.voting.dto.*;
import fit.iuh.evaluation.voting.service.VotingService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/voting")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Anonymous Electronic Voting", description = "Bỏ phiếu kín điện tử cấp Trường theo ADR-010")
public class VoteSessionController {

    VotingService votingService;
    org.springframework.core.env.Environment env;

    @PostMapping("/sessions")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Tạo mới phiên bỏ phiếu kín điện tử")
    public ApiResponse<VoteSessionResponseDto> createSession(@RequestBody @Valid CreateVoteSessionRequest request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.createSession(request, actorId))
                .build();
    }

    @GetMapping("/sessions")
    @Operation(summary = "Lấy danh sách các phiên bỏ phiếu")
    public ApiResponse<List<VoteSessionResponseDto>> getSessions(@RequestParam(required = false) String periodId) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<List<VoteSessionResponseDto>>builder()
                .result(votingService.getSessions(periodId, actorId))
                .build();
    }

    @GetMapping("/sessions/{id}")
    @Operation(summary = "Xem chi tiết phiên bỏ phiếu (kèm danh sách ứng viên và trạng thái của cử tri)")
    public ApiResponse<VoteSessionResponseDto> getSessionDetail(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.getSessionDetail(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/open")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Mở phiên bỏ phiếu để bắt đầu nhận phiếu")
    public ApiResponse<VoteSessionResponseDto> openSession(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.openSession(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/close")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service (trưởng đơn vị / thư ký / thư ký cuộc họp)
    @Operation(summary = "Đóng phiên bỏ phiếu và thực hiện kiểm phiếu tự động")
    public ApiResponse<VoteSessionResponseDto> closeSession(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.closeSession(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/publish")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Công bố kết quả kiểm phiếu cho toàn thể Hội đồng / Đơn vị")
    public ApiResponse<VoteSessionResponseDto> publishResults(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.publishResults(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/vote")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Thực hiện bỏ phiếu kín ẩn danh (ADR-010)")
    public ApiResponse<String> submitBallot(@PathVariable String id, @RequestBody @Valid SubmitBallotRequest request) {
        String voterId = SecurityContextHolder.getContext().getAuthentication().getName();
        votingService.submitBallot(id, request, voterId);
        return ApiResponse.<String>builder()
                .result("Bỏ phiếu thành công! Phiếu bầu của bạn đã được ghi nhận ẩn danh.")
                .build();
    }

    @GetMapping("/sessions/{id}/results")
    @Operation(summary = "Xem biên bản tổng hợp kết quả bầu cử")
    public ApiResponse<VotingResultsSummaryDto> getResultsSummary(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VotingResultsSummaryDto>builder()
                .result(votingService.getResultsSummary(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/simulate-votes")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Mô phỏng bỏ phiếu tự động của các thành viên dự họp")
    public ApiResponse<VoteSessionResponseDto> simulateVotes(@PathVariable String id) {
        // công cụ kiểm thử: chỉ khi bật APP_TEST_TOOLS_ENABLED
        if (!env.getProperty("app.test-tools.enabled", Boolean.class, false))
            throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED, "Công cụ kiểm thử đang tắt.");
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.simulateCouncilVotes(id, actorId))
                .build();
    }

    /** signature: chữ ký Trưởng đơn vị ký tại chỗ (data URL); trống thì dùng chữ ký Profile. */
    public record CompleteMeetingRequest(String periodId, String departmentId, String signature) {}

    @PostMapping("/unit-sessions/complete")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service
    @Operation(summary = "Hoàn thành họp: ký Mẫu 6 (chữ ký Trưởng đơn vị) cho người được bầu CSTĐCS")
    public ApiResponse<String> complete(@RequestBody CompleteMeetingRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<String>builder().result(votingService.completeMeeting(r.periodId(), r.departmentId(), r.signature(), actorId)).build();
    }

    public record UnitScheduleRequest(@jakarta.validation.constraints.NotBlank String periodId,
                                      @jakarta.validation.constraints.NotBlank String departmentId,
                                      @jakarta.validation.constraints.NotNull VotingService.UnitVoteSchedule schedule) {}

    @GetMapping("/unit-sessions/schedule")
    @PreAuthorize("isAuthenticated()") // quyền xem theo đơn vị kiểm ở service
    @Operation(summary = "Lịch bỏ phiếu bình xét online của đơn vị (và mở / đóng các vòng đã tới giờ)")
    public ApiResponse<VotingService.UnitVoteScheduleView> unitSchedule(@RequestParam String periodId, @RequestParam String departmentId) {
        return ApiResponse.<VotingService.UnitVoteScheduleView>builder().result(votingService.unitSchedule(periodId, departmentId)).build();
    }

    @PutMapping("/unit-sessions/schedule")
    @PreAuthorize("isAuthenticated()") // chỉ Trưởng đơn vị — kiểm ở service
    @Operation(summary = "Trưởng khoa đặt lịch 3 vòng bỏ phiếu (vòng 3 tuỳ chọn)")
    public ApiResponse<VotingService.UnitVoteScheduleView> saveUnitSchedule(@RequestBody @Valid UnitScheduleRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VotingService.UnitVoteScheduleView>builder()
                .result(votingService.saveUnitSchedule(r.periodId(), r.departmentId(), r.schedule(), actorId)).build();
    }

    public record TiePickRequest(String periodId, String departmentId, java.util.List<String> evaluationIds, String reason) {}

    public record OverCeilingRequest(String periodId, String departmentId, String evaluationId, boolean add, String reason) {}

    @PostMapping("/unit-sessions/over-ceiling")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service
    @Operation(summary = "Trưởng khoa đề nghị / bỏ đề nghị CSTĐCS vượt trần 15% (người > 50% phiếu ngoài suất, bắt buộc lý do)")
    public ApiResponse<VoteSessionResponseDto> overCeiling(@RequestBody OverCeilingRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.overCeilingCstdcs(r.periodId(), r.departmentId(), r.evaluationId(), r.add(), r.reason(), actorId)).build();
    }

    @PostMapping("/unit-sessions/tie-pick")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service
    @Operation(summary = "Bằng tỷ lệ ở suất cuối: Trưởng khoa chọn người lấy suất CSTĐCS (bắt buộc lý do)")
    public ApiResponse<VoteSessionResponseDto> pickTie(@RequestBody TiePickRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.pickTiedCstdcs(r.periodId(), r.departmentId(), r.evaluationIds(), r.reason(), actorId)).build();
    }

    public record RerateRequest(fit.iuh.evaluation.engine.enums.AnnualEvaluationRating rating, String note) {}

    public record StartSchoolVoteRequest(@jakarta.validation.constraints.NotBlank String periodId,
                                         @jakarta.validation.constraints.NotNull fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind,
                                         int durationMinutes, int attendeeCount) {}

    public record SchoolPaperRequest(@jakarta.validation.constraints.NotBlank String periodId,
                                     @jakarta.validation.constraints.NotNull fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind,
                                     int attendeeCount, java.util.Map<String, Integer> agreeVotes) {}

    private static final String SCHOOL_ROLES = "hasAnyRole('ADMIN', 'ADMIN_TCHC')";

    @PostMapping("/school-sessions")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "PHASE-15: mở vòng bỏ phiếu Hội đồng trường (nhóm B)")
    public ApiResponse<VoteSessionResponseDto> startSchoolSession(@RequestBody @Valid StartSchoolVoteRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.startSchoolSession(r.periodId(), r.kind(), r.durationMinutes(), r.attendeeCount(), actorId)).build();
    }

    @PostMapping("/school-sessions/paper")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "PHASE-15: nhập kết quả phiếu giấy của Hội đồng trường")
    public ApiResponse<VoteSessionResponseDto> recordSchoolPaper(@RequestBody @Valid SchoolPaperRequest r) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.recordPaperSchoolResult(r.periodId(), r.kind(), r.attendeeCount(), r.agreeVotes(), actorId)).build();
    }

    @GetMapping("/school-sessions/current")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "PHASE-15: vòng Hội đồng trường gần nhất (null nếu chưa mở)")
    public ApiResponse<VoteSessionResponseDto> currentSchoolSession(@RequestParam String periodId,
                                                                    @RequestParam fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder().result(votingService.currentSchoolSession(periodId, kind, actorId)).build();
    }

    @GetMapping("/unit-sessions/current")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Phiên bỏ phiếu đơn vị gần nhất (null nếu chưa mở)")
    public ApiResponse<VoteSessionResponseDto> currentUnitSession(@RequestParam String periodId, @RequestParam String departmentId,
                                                                  @RequestParam fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.currentUnitSession(periodId, departmentId, kind, actorId))
                .build();
    }

    @GetMapping("/sessions/open-for-me")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Các cuộc bỏ phiếu đang mở mà người đăng nhập được tham gia")
    public ApiResponse<java.util.List<VoteSessionResponseDto>> openForMe() {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.List<VoteSessionResponseDto>>builder().result(votingService.openForMe(actorId)).build();
    }

    @PutMapping("/unit-ratings/{evaluationId}")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service (trưởng đơn vị / thư ký / thư ký cuộc họp)
    @Operation(summary = "Xếp loại lại người không đạt quá 50% đồng ý ở vòng 1")
    public ApiResponse<String> rerate(@PathVariable String evaluationId, @RequestBody RerateRequest request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        var e = votingService.rerate(evaluationId, request.rating(), request.note(), actorId);
        return ApiResponse.<String>builder().result(e.getUnitRating().name()).build();
    }

    @GetMapping("/unit-sessions/cstdcs-preview")
    @PreAuthorize("isAuthenticated()") // quyền điều hành kiểm ở service (trưởng đơn vị / thư ký / thư ký cuộc họp)
    @Operation(summary = "Người đăng ký CSTĐCS còn đủ điều kiện sau họp không (mức đơn vị chốt + điểm tháng thật)")
    public ApiResponse<java.util.List<VotingService.CstdcsPreviewItem>> cstdcsPreview(@RequestParam String periodId, @RequestParam String departmentId) {
        return ApiResponse.<java.util.List<VotingService.CstdcsPreviewItem>>builder().result(votingService.cstdcsPreview(periodId, departmentId)).build();
    }
}
