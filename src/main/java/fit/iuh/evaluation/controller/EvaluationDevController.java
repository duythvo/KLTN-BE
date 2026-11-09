package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.runner.EvaluationDataResetRunner;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ees/v1/dev")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "EES - Dev Utilities", description = "Tiện ích reset data và seed tài khoản thử nghiệm")
public class EvaluationDevController {

    EvaluationDataResetRunner resetRunner;

    @PostMapping("/reset-and-seed")
    @Operation(summary = "Reset toàn bộ dữ liệu đánh giá viên chức (bảo toàn 100% dữ liệu sáng kiến) và khởi tạo tài khoản demo")
    public ApiResponse<String> resetAndSeed() {
        resetRunner.resetAllEvaluationData();
        return ApiResponse.<String>builder()
                .result("Reset thành công toàn bộ dữ liệu đánh giá viên chức! Đã khởi tạo các tài khoản demo: gv_normal, gv_dangvien, bithu_chibo, truongkhoa_cntt, thuky_cntt, hoidong_truong (mật khẩu: Password123!)")
                .build();
    }

    @GetMapping("/users-summary")
    @Operation(summary = "Xem tổng quan danh sách user đang có trên database")
    public ApiResponse<Object> getUsersSummary() {
        return ApiResponse.builder()
                .result(resetRunner.getUsersSummary())
                .build();
    }
}

