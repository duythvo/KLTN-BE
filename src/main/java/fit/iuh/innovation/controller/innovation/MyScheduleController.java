package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.MyScheduleService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Trang chủ: đợt đang hoạt động, giai đoạn hiện tại và hạn gần nhất theo khoa của người đăng nhập.
 */
@RestController
@RequestMapping("/api/innovation-rounds/my-schedule")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
public class MyScheduleController {
    private final MyScheduleService service;

    @GetMapping
    @Operation(summary = "Lịch các đợt đang hoạt động của tôi")
    public ApiResponse<List<MyScheduleService.RoundSchedule>> mine() {
        return ApiResponse.<List<MyScheduleService.RoundSchedule>>builder()
                .result(service.mine())
                .build();
    }
}
