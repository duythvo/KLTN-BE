package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.FacultyDecisionService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Khoa duyệt thẳng sáng kiến không chấm điểm. */
@RestController
@RequestMapping("/api/faculty-decisions")
@RequiredArgsConstructor
public class FacultyDecisionController {
    private final FacultyDecisionService service;

    public record DecisionRequest(List<String> innovationIds, boolean approve) {}

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Khoa duyệt / không duyệt sáng kiến không chấm điểm")
    public ApiResponse<FacultyDecisionService.Result> decide(@RequestBody DecisionRequest request) {
        return ApiResponse.<FacultyDecisionService.Result>builder()
                .result(service.decide(request.innovationIds(), request.approve()))
                .build();
    }
}
