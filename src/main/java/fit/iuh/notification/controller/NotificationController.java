package fit.iuh.notification.controller;

import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Chuông thông báo của người đang đăng nhập. */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class NotificationController {
    private final NotificationService notifications;

    @GetMapping
    public ApiResponse<NotificationService.PageDto> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<NotificationService.PageDto>builder()
                .result(notifications.mine(page, size))
                .build();
    }

    @GetMapping("/unread-count")
    public ApiResponse<Long> unreadCount() {
        return ApiResponse.<Long>builder().result(notifications.unreadCount()).build();
    }

    @PutMapping("/{id}/read")
    public ApiResponse<NotificationService.NotificationDto> markRead(@PathVariable String id) {
        return ApiResponse.<NotificationService.NotificationDto>builder()
                .result(notifications.markRead(id))
                .build();
    }

    @PutMapping("/read-all")
    public ApiResponse<Integer> markAllRead() {
        return ApiResponse.<Integer>builder().result(notifications.markAllRead()).build();
    }
}
