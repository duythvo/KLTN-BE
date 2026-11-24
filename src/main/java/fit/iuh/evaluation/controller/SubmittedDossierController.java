package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.service.SubmittedDossierService;
import fit.iuh.shared.dto.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Trang "Hồ sơ đã nộp": danh sách các đợt để mở lại và tải bộ hồ sơ. */
@RestController
@RequestMapping("/api/ees/v1/submitted-dossiers")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class SubmittedDossierController {
    private final SubmittedDossierService service;

    @GetMapping("/units")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA', 'TRUONG_DON_VI', 'ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    public ApiResponse<List<SubmittedDossierService.UnitItem>> units() {
        return ApiResponse.<List<SubmittedDossierService.UnitItem>>builder().result(service.units()).build();
    }

    @GetMapping("/mine")
    public ApiResponse<List<SubmittedDossierService.PersonalItem>> mine() {
        return ApiResponse.<List<SubmittedDossierService.PersonalItem>>builder().result(service.mine()).build();
    }
}
