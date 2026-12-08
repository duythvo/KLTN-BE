package fit.iuh.innovation.ai;

import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.InnovationAccess;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mức trùng của một trang danh sách (nhãn cạnh trạng thái) — 1 request cho cả trang, như /review-progress. */
@RestController
@RequiredArgsConstructor
public class DuplicateLevelController {
    private final DuplicateCheckRepository checks;
    private final InnovationRepository innovations;
    private final InnovationAccess access;

    /** id → mức (NONE…DUPLICATE); chỉ sáng kiến người gọi xem được và đã có kết quả. */
    @GetMapping("/api/innovations/duplicate-levels")
    @Transactional(readOnly = true)
    public ApiResponse<Map<String, String>> levels(@RequestParam List<String> ids) {
        Map<String, String> out = new HashMap<>();
        var levels = checks.findAllById(ids.stream().limit(100).toList());
        if (levels.isEmpty()) return ApiResponse.<Map<String, String>>builder().result(out).build();
        for (var idea : innovations.findAllById(levels.stream().map(DuplicateCheck::getInnovationId).toList())) {
            try { access.requireRead(idea); } catch (AppException e) { continue; }
            levels.stream().filter(c -> c.getInnovationId().equals(idea.getId()) && c.getLevel() != null)
                    .findFirst().ifPresent(c -> out.put(idea.getId(), c.getLevel()));
        }
        return ApiResponse.<Map<String, String>>builder().result(out).build();
    }
}
