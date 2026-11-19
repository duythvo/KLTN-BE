package fit.iuh.evaluation.history;

import fit.iuh.shared.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The signed-in staff member's own emulation history (ratings, titles, awards of past years). */
@RestController
@RequestMapping("/api/ees/v1/my-history")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class PersonalHistoryController {
    private final PersonalHistoryService history;

    @GetMapping
    public ApiResponse<List<PersonalHistoryService.Item>> mine() {
        return ApiResponse.<List<PersonalHistoryService.Item>>builder().result(history.mine()).build();
    }

    @PostMapping
    public ApiResponse<PersonalHistoryService.Item> create(@RequestBody PersonalHistoryService.Item item) {
        return ApiResponse.<PersonalHistoryService.Item>builder().result(history.create(item)).build();
    }

    @PutMapping("/{id}")
    public ApiResponse<PersonalHistoryService.Item> update(@PathVariable String id, @RequestBody PersonalHistoryService.Item item) {
        return ApiResponse.<PersonalHistoryService.Item>builder().result(history.update(id, item)).build();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable String id) {
        history.delete(id);
        return ApiResponse.<Void>builder().build();
    }

    @PostMapping("/import")
    public ApiResponse<List<PersonalHistoryService.Item>> importRows(@RequestBody List<PersonalHistoryService.Item> rows) {
        return ApiResponse.<List<PersonalHistoryService.Item>>builder().result(history.importRows(rows)).build();
    }
}
