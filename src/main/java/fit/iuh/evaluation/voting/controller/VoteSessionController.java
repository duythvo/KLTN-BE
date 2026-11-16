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

    @PostMapping("/sessions")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Mở phiên bỏ phiếu để bắt đầu nhận phiếu")
    public ApiResponse<VoteSessionResponseDto> openSession(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.openSession(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/close")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Đóng phiên bỏ phiếu và thực hiện kiểm phiếu tự động")
    public ApiResponse<VoteSessionResponseDto> closeSession(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.closeSession(id, actorId))
                .build();
    }

    @PostMapping("/sessions/{id}/publish")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Mô phỏng bỏ phiếu tự động của các thành viên dự họp")
    public ApiResponse<VoteSessionResponseDto> simulateVotes(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<VoteSessionResponseDto>builder()
                .result(votingService.simulateCouncilVotes(id, actorId))
                .build();
    }
}

