package fit.iuh.evaluation.history;

import fit.iuh.evaluation.history.AchievementHistoryService.Item;
import fit.iuh.shared.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Lịch sử thi đua của chính cán bộ đang đăng nhập (xếp loại, danh hiệu, khen thưởng các năm trước). */
@RestController
@RequestMapping("/api/ees/v1/my-history")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class PersonalHistoryController {
    private final AchievementHistoryService history;

    @GetMapping
    public ApiResponse<List<Item>> mine() {
        return ApiResponse.<List<Item>>builder().result(history.mine()).build();
    }

    @PostMapping
    public ApiResponse<Item> create(@RequestBody Item item) {
        return ApiResponse.<Item>builder().result(history.create(item)).build();
    }

    @PutMapping("/{id}")
    public ApiResponse<Item> update(@PathVariable String id, @RequestBody Item item) {
        return ApiResponse.<Item>builder().result(history.update(id, item)).build();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable String id) {
        history.delete(id);
        return ApiResponse.<Void>builder().build();
    }

    @PostMapping("/import")
    public ApiResponse<List<Item>> importRows(@RequestBody List<Item> rows) {
        return ApiResponse.<List<Item>>builder().result(history.importRows(rows)).build();
    }
}
