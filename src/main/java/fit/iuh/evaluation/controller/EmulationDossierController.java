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
    fit.iuh.evaluation.storage.EvaluationFileStorage fileStorage;
    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;
    fit.iuh.evaluation.archive.DossierSnapshotService snapshots;
    fit.iuh.evaluation.archive.DossierSummaryRenderer summaryRenderer;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_KHOA', 'ADMIN_TCHC') or @evaluationAccessPolicy.isCouncilMemberOf(#periodId)")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Lưu bản nháp hồ sơ thi đua đơn vị (Tờ trình 01, Biên bản 02, Danh sách đề xuất)")
    public ApiResponse<EmulationDossierResponseDto> saveDraft(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @PreAuthorize("hasRole('QUAN_TRI_VIEN_KHOA')") // chỉ trưởng đơn vị ký duyệt & nộp
    @Operation(summary = "Trưởng đơn vị nộp chính thức hồ sơ thi đua (kiểm soát trần 15% CSTĐCS, khóa bi quan, scan chữ ký)")
    public ApiResponse<EmulationDossierResponseDto> submitDossier(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        // 3 file tổng hợp: server điền và lưu ngay (trước khi nộp — thiếu mẫu thì trang quay về cách cũ, chưa nộp gì)
        if (request.getSummaryDocs() != null && !request.getSummaryDocs().isEmpty()) {
            access.requireDepartment(request.getDepartmentId());
            var keys = summaryRenderer.renderAndStore(request.getPeriodId(), request.getDepartmentId(), request.getSummaryDocs());
            if (keys.containsKey("PROPOSAL")) request.setScannedProposalUrl(keys.get("PROPOSAL"));
            if (keys.containsKey("SUMMARY")) request.setScannedSummaryListUrl(keys.get("SUMMARY"));
            if (keys.containsKey("COLLECTIVE")) request.setScannedCollectiveReportUrl(keys.get("COLLECTIVE"));
        }
        // nộp (transaction riêng, đã commit) rồi chốt bộ hồ sơ ngay trong request này; chốt lỗi không làm hỏng việc nộp
        EmulationDossierResponseDto submitted = emulationDossierService.submitDossier(request, actorPersonalId);
        if (request.getSnapshot() != null && submitted.getId() != null) {
            try {
                var chot = snapshots.snapshot(submitted.getId(), request.getSnapshot());
                submitted.setSnapshotKeys(chot.keys());
                submitted.setSnapshotSkipped(chot.skipped());
                submitted.setSnapshotFailed(chot.failed());
            } catch (RuntimeException e) {
                submitted.setSnapshotFailed(java.util.List.of(new fit.iuh.evaluation.archive.DossierSnapshotService.Failure("*", "Bộ hồ sơ",
                        (e.getMessage() == null ? "Chưa chốt được bộ hồ sơ" : e.getMessage()) + " Đã nộp — bấm “Chốt bộ hồ sơ” để chốt lại.")));
            }
        }
        return ApiResponse.<EmulationDossierResponseDto>builder().result(submitted).build();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC')")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC')")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy toàn bộ hồ sơ thi đua của các đơn vị trong đợt")
    public ApiResponse<List<EmulationDossierResponseDto>> getDossiersByPeriod(@RequestParam String periodId) {
        return ApiResponse.<List<EmulationDossierResponseDto>>builder()
                .result(emulationDossierService.getDossiersByPeriod(periodId))
                .build();
    }

    @GetMapping("/leader-comments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_KHOA', 'ADMIN_TCHC') or @evaluationAccessPolicy.isCouncilMemberOf(#periodId)")
    @Operation(summary = "Nhận xét của lãnh đạo (Mẫu 01/02 III) và ý kiến tập thể của từng người")
    public ApiResponse<java.util.Map<String, Object>> leaderComments(@RequestParam String periodId, @RequestParam String departmentId) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder().result(emulationDossierService.getLeaderComments(periodId, departmentId, actor)).build();
    }

    /** extraValues: biến mới của phần nhận xét lãnh đạo (mẫu Mẫu 01 của đợt). */
    public record LeaderCommentRequest(String periodId, String departmentId, java.util.List<String> evaluationIds, String comment,
                                       java.util.Map<String, Object> extraValues) {}

    @PutMapping("/leader-comments")
    @PreAuthorize("hasRole('QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Áp dụng một nhận xét của lãnh đạo cho nhiều người (sau khi họp xong)")
    public ApiResponse<java.util.Map<String, Object>> applyLeaderComment(@RequestBody LeaderCommentRequest r) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder()
                .result(emulationDossierService.applyLeaderComment(r.periodId(), r.departmentId(), r.evaluationIds(), r.comment(), r.extraValues(), actor)).build();
    }

    @PostMapping("/{id}/snapshot")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_KHOA', 'ADMIN_TCHC')") // TC-HC chốt bù sau khi đã xử lý nguyên nhân lỗi
    @Operation(summary = "Chốt dữ liệu bộ hồ sơ đã nộp (Mẫu 07, từng người 01/03/6, mẫu bổ sung) — file tạo khi mở lần đầu; chỉ thêm mã còn thiếu")
    public ApiResponse<fit.iuh.evaluation.archive.DossierSnapshotService.Result> snapshot(@PathVariable String id,
            @RequestBody fit.iuh.evaluation.archive.DossierSnapshotService.Request request) {
        return ApiResponse.<fit.iuh.evaluation.archive.DossierSnapshotService.Result>builder().result(snapshots.snapshot(id, request)).build();
    }

    @GetMapping("/{id}/documents")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "File một tài liệu của bộ hồ sơ đã chốt (tạo từ dữ liệu đã chốt nếu chưa có); 404 nếu tài liệu chưa chốt")
    public org.springframework.http.ResponseEntity<byte[]> document(@PathVariable String id, @RequestParam String key) {
        var doc = snapshots.document(id, key);
        if (doc == null) return org.springframework.http.ResponseEntity.notFound().build();
        String lower = doc.fileName().toLowerCase();
        var type = lower.endsWith(".xlsx") ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                : "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(type))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, org.springframework.http.ContentDisposition.attachment()
                        .filename(doc.fileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(doc.bytes());
    }

    @PostMapping("/{id}/archived-files")
    @PreAuthorize("hasRole('QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Ghi nhận file bộ hồ sơ đã nộp (Mẫu 7, từng người 01/02, 03, 6) — chỉ thêm, không ghi đè")
    public ApiResponse<java.util.Map<String, String>> addArchivedFiles(@PathVariable String id, @RequestBody java.util.Map<String, String> files) {
        return ApiResponse.<java.util.Map<String, String>>builder().result(emulationDossierService.addArchivedFiles(id, files)).build();
    }

    @PostMapping(value = "/scans", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Tải lên bản scan có chữ ký (Tờ trình, Biên bản họp, Báo cáo thành tích tập thể): PDF / JPG / PNG ≤ 10 MB")
    public ApiResponse<java.util.Map<String, String>> uploadScan(@RequestParam("file") org.springframework.web.multipart.MultipartFile file,
                                                                @RequestParam String periodId, @RequestParam String departmentId) {
        access.requireDepartment(departmentId);
        String key = fileStorage.storeDossierScan(file, periodId, departmentId);
        return ApiResponse.<java.util.Map<String, String>>builder()
                .result(java.util.Map.of("objectKey", key, "fileName", fit.iuh.evaluation.storage.EvaluationFileStorage.displayName(key))).build();
    }

    @GetMapping("/scans")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Xem bản scan hồ sơ thi đua (đơn vị đó, TC-HC, Hội đồng trường)")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> downloadScan(@RequestParam String key) {
        String dept = fit.iuh.evaluation.storage.EvaluationFileStorage.dossierScanDepartment(key);
        if (dept == null) throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.INVALID_REQUEST, "Đường dẫn tệp không hợp lệ.");
        access.requireDepartment(dept);
        String name = fit.iuh.evaluation.storage.EvaluationFileStorage.displayName(key);
        String lower = name.toLowerCase();
        boolean office = lower.endsWith(".docx") || lower.endsWith(".xlsx");
        var type = lower.endsWith(".pdf") ? org.springframework.http.MediaType.APPLICATION_PDF
                : lower.endsWith(".png") ? org.springframework.http.MediaType.IMAGE_PNG
                : lower.endsWith(".docx") ? org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                : lower.endsWith(".xlsx") ? org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                : org.springframework.http.MediaType.IMAGE_JPEG;
        return org.springframework.http.ResponseEntity.ok().contentType(type)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, (office ? org.springframework.http.ContentDisposition.attachment() : org.springframework.http.ContentDisposition.inline())
                        .filename(name, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(fileStorage.load(key));
    }
}
