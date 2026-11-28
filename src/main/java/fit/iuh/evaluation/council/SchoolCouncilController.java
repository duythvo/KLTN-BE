package fit.iuh.evaluation.council;

import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** GĐ3 Công bố: Hội đồng trường duyệt hồ sơ các khoa. */
@RestController
@RequestMapping("/api/ees/v1/school-council")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
public class SchoolCouncilController {

    private static final String VIEWERS = "hasAnyRole('ADMIN', 'ADMIN_TCHC') or @evaluationAccessPolicy.isCouncilMemberOf(#periodId)";

    private final SchoolCouncilService service;

    public record VoteRequest(Boolean agree) {}

    @GetMapping("/member-candidates")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC')")
    public ApiResponse<List<SchoolCouncilService.Member>> memberCandidates() {
        return ApiResponse.<List<SchoolCouncilService.Member>>builder().result(service.memberCandidates()).build();
    }

    /** Lịch sử tham gia Hội đồng trường của tôi (thành viên tạm thời theo đợt). */
    @GetMapping("/my-history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<Map<String, Object>>> myHistory() {
        return ApiResponse.<List<Map<String, Object>>>builder().result(service.myHistory()).build();
    }

    @GetMapping("/{periodId}")
    @PreAuthorize(VIEWERS)
    public ApiResponse<Map<String, Object>> view(@PathVariable String periodId) {
        return ApiResponse.<Map<String, Object>>builder().result(service.view(periodId)).build();
    }

    @PostMapping("/{periodId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC')")
    public ApiResponse<Map<String, Object>> create(@PathVariable String periodId, @RequestBody SchoolCouncilService.CreateRequest request) {
        return ApiResponse.<Map<String, Object>>builder().result(service.create(periodId, request)).build();
    }

    @PostMapping("/votes/{sessionId}")
    @PreAuthorize("isAuthenticated()") // thành viên hội đồng của đợt — kiểm ở service
    public ApiResponse<Map<String, Object>> vote(@PathVariable String sessionId, @RequestBody VoteRequest request) {
        if (request == null || request.agree() == null)
            throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.INVALID_REQUEST, "Chọn Đồng ý hoặc Không đồng ý.");
        return ApiResponse.<Map<String, Object>>builder().result(service.vote(sessionId, request.agree())).build();
    }
}
