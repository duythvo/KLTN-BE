package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationDecisionRequest;
import fit.iuh.innovation.service.innovation.ScoringRuleSetService;
import fit.iuh.shared.dto.response.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** REST API {@code /api/scoring-rule-sets}: thư viện bộ quy tắc chấm (quyết định ban hành). */
@RestController
@RequestMapping("/api/scoring-rule-sets")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
public class ScoringRuleSetController {
    private final ScoringRuleSetService service;

    private <T> ApiResponse<T> response(T result) {
        return ApiResponse.<T>builder().result(result).build();
    }

    @GetMapping
    public ApiResponse<List<ScoringRuleSetService.RuleSet>> list(
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return response(service.list(includeArchived));
    }

    @GetMapping("/search")
    public ApiResponse<fit.iuh.shared.dto.response.PageResponse<ScoringRuleSetService.RuleSet>>
            search(
                    @RequestParam(required = false) String keyword,
                    @RequestParam(required = false) String status,
                    @RequestParam(defaultValue = "0") int page,
                    @RequestParam(defaultValue = "5") int size) {
        return response(service.search(keyword, status, page, size));
    }

    @GetMapping("/default")
    public ApiResponse<ScoringRuleSetService.RuleSet> defaults() {
        return response(service.defaults());
    }

    @GetMapping("/{id}")
    public ApiResponse<ScoringRuleSetService.RuleSet> get(@PathVariable String id) {
        return response(service.get(id));
    }

    @PostMapping
    public ApiResponse<ScoringRuleSetService.RuleSet> create(
            @RequestBody InnovationDecisionRequest request) {
        return response(service.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ScoringRuleSetService.RuleSet> update(
            @PathVariable String id, @RequestBody InnovationDecisionRequest request) {
        return response(service.update(id, request));
    }

    @PatchMapping("/{id}/default")
    public ApiResponse<ScoringRuleSetService.RuleSet> makeDefault(@PathVariable String id) {
        return response(service.makeDefault(id));
    }

    @PatchMapping("/{id}/archive")
    public ApiResponse<ScoringRuleSetService.RuleSet> archive(@PathVariable String id) {
        return response(service.archive(id));
    }
}
