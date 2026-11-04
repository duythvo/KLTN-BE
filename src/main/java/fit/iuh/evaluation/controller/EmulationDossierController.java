package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;
import fit.iuh.evaluation.service.EmulationDossierService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/emulation-dossiers")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Unit Emulation Dossier (Module 3)", description = "Bình xét Thi đua cấp Đơn vị (Tờ trình 01, Biên bản 02, Trần 15%)")
public class EmulationDossierController {

    EmulationDossierService emulationDossierService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy hồ sơ bình xét thi đua của đơn vị")
    public ApiResponse<EmulationDossierResponseDto> getDossier(
            @RequestParam String periodId,
            @RequestParam String departmentId
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.getDossier(periodId, departmentId, actorPersonalId))
                .build();
    }

    @PostMapping("/draft")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Lưu bản nháp hồ sơ thi đua đơn vị (Tờ trình 01, Biên bản 02, Danh sách đề xuất)")
    public ApiResponse<EmulationDossierResponseDto> saveDraft(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Trưởng đơn vị nộp chính thức hồ sơ thi đua (kiểm soát trần 15% CSTĐCS, khóa bi quan, scan chữ ký)")
    public ApiResponse<EmulationDossierResponseDto> submitDossier(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.submitDossier(request, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Hội đồng cấp Trường phê duyệt gói hồ sơ thi đua của đơn vị")
    public ApiResponse<EmulationDossierResponseDto> approveDossier(
            @PathVariable String id,
            @RequestParam(required = false) String councilNote
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.approveDossier(id, councilNote, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Hội đồng cấp Trường trả về hồ sơ thi đua yêu cầu đơn vị chỉnh sửa")
    public ApiResponse<EmulationDossierResponseDto> returnDossier(
            @PathVariable String id,
            @RequestParam String reason
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.returnDossier(id, reason, actorPersonalId))
                .build();
    }

    @GetMapping("/by-period")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy toàn bộ hồ sơ thi đua của các đơn vị trong đợt")
    public ApiResponse<List<EmulationDossierResponseDto>> getDossiersByPeriod(@RequestParam String periodId) {
        return ApiResponse.<List<EmulationDossierResponseDto>>builder()
                .result(emulationDossierService.getDossiersByPeriod(periodId))
                .build();
    }
}

