package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.service.PersonalEvaluationService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;


import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/personal-evaluations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Personal Evaluations (Module 1)", description = "Kê khai & Tự đánh giá cá nhân (Mẫu 01, Mẫu 6, Nhập hộ)")
public class PersonalEvaluationController {

    PersonalEvaluationService evaluationService;

    @GetMapping("/my-dossier")
    @Operation(summary = "Lấy hồ sơ tự đánh giá của cán bộ đăng nhập trong đợt (tự động điền dữ liệu nếu chưa có)")
    public ApiResponse<PersonalEvaluationResponseDto> getMyEvaluation(@RequestParam String periodId) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.getMyEvaluation(periodId, actorPersonalId))
                .build();
    }

    @PostMapping("/draft")
    @Operation(summary = "Lưu bản nháp hồ sơ tự đánh giá cá nhân")
    public ApiResponse<PersonalEvaluationResponseDto> saveDraft(@RequestBody @Valid PersonalEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @Operation(summary = "Nộp chính thức hồ sơ tự đánh giá (có kiểm tra hạn chót 10/7, scan chữ ký nếu nộp hộ)")
    public ApiResponse<PersonalEvaluationResponseDto> submitEvaluation(@RequestBody @Valid PersonalEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.submitEvaluation(request, actorPersonalId))
                .build();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết hồ sơ tự đánh giá theo ID")
    public ApiResponse<PersonalEvaluationResponseDto> getEvaluationById(@PathVariable String id) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.getEvaluationById(id, actorPersonalId))
                .build();
    }

    @GetMapping("/department/{departmentId}")
    @PreAuthorize("isAuthenticated()") // phạm vi kiểm ở service (đơn vị mình, toàn trường, hoặc thư ký cuộc họp của đơn vị)
    @Operation(summary = "Lấy danh sách hồ sơ tự đánh giá của toàn bộ cán bộ trong đơn vị")
    public ApiResponse<List<PersonalEvaluationResponseDto>> getEvaluationsByDepartment(
            @PathVariable String departmentId,
            @RequestParam String periodId) {
        return ApiResponse.<List<PersonalEvaluationResponseDto>>builder()
                .result(evaluationService.getEvaluationsByDepartment(periodId, departmentId,
                        SecurityContextHolder.getContext().getAuthentication().getName()))
                .build();
    }
}
