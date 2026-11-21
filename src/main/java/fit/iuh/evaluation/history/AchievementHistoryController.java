package fit.iuh.evaluation.history;

import fit.iuh.evaluation.history.AchievementHistoryService.Item;
import fit.iuh.shared.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Duyệt lịch sử thi đua cá nhân (lãnh đạo đơn vị) và lịch sử tập thể của đơn vị.
 * Phân quyền chi tiết theo đơn vị nằm trong {@link AchievementHistoryService}.
 */
@RestController
@RequestMapping("/api/ees/v1/achievement-history")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AchievementHistoryController {
    private final AchievementHistoryService history;

    /** Lịch sử cá nhân của cán bộ trong đơn vị theo trạng thái (mặc định PENDING). */
    @GetMapping("/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TRUONG_KHOA', 'TRUONG_DON_VI')")
    public ApiResponse<List<Item>> forReview(@RequestParam(required = false) String departmentId,
                                             @RequestParam(required = false) AchievementRecord.Status status) {
        return ApiResponse.<List<Item>>builder().result(history.personalForReview(departmentId, status)).build();
    }

    @PutMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    public ApiResponse<Item> verify(@PathVariable String id) {
        return ApiResponse.<Item>builder().result(history.verify(id)).build();
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    public ApiResponse<Item> reject(@PathVariable String id, @RequestBody Map<String, String> body) {
        return ApiResponse.<Item>builder().result(history.reject(id, body != null ? body.get("note") : null)).build();
    }

    // ---- Lịch sử tập thể đơn vị ----

    @GetMapping("/units/{departmentId}")
    public ApiResponse<List<Item>> unitHistory(@PathVariable String departmentId) {
        return ApiResponse.<List<Item>>builder().result(history.unitHistory(departmentId)).build();
    }

    @PostMapping("/units/{departmentId}")
    public ApiResponse<Item> createUnit(@PathVariable String departmentId, @RequestBody Item item) {
        return ApiResponse.<Item>builder().result(history.createUnit(departmentId, item)).build();
    }

    @PutMapping("/units/{departmentId}/{id}")
    public ApiResponse<Item> updateUnit(@PathVariable String departmentId, @PathVariable String id, @RequestBody Item item) {
        return ApiResponse.<Item>builder().result(history.updateUnit(departmentId, id, item)).build();
    }

    @DeleteMapping("/units/{departmentId}/{id}")
    public ApiResponse<Void> deleteUnit(@PathVariable String departmentId, @PathVariable String id) {
        history.deleteUnit(departmentId, id);
        return ApiResponse.<Void>builder().build();
    }
}
