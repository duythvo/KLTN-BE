package fit.iuh.shared.controller.user;

import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.service.admin.StorageRestoreService;
import fit.iuh.shared.service.admin.SystemBackupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.*;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** REST API {@code /admin}: quản trị hệ thống — sao lưu / khôi phục kho file, nhật ký thao tác. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin")
@PreAuthorize("hasAnyRole('ADMIN')")
public class SystemAdminController {
    private final SystemBackupService backups;
    private final AdminAuditRepository audit;
    private final StorageRestoreService restore;

    public record BackupRequest(
            @NotNull SystemBackup.Type type, @Size(max = 500) String description) {}

    public record RestoreRequest(
            @NotBlank String uploadId, @NotNull StorageRestoreService.Mode mode, boolean dryRun) {}

    @GetMapping("/backups")
    public ApiResponse<PageResponse<SystemBackup>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) SystemBackup.Type type,
            @RequestParam(required = false) SystemBackup.Status status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.<PageResponse<SystemBackup>>builder()
                .result(PageResponse.from(backups.list(page, size, type, status, keyword)))
                .build();
    }

    @PostMapping("/backups")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<SystemBackup> create(@RequestBody @Valid BackupRequest request) {
        return ApiResponse.<SystemBackup>builder()
                .result(backups.create(request.type(), request.description()))
                .build();
    }

    @GetMapping("/backups/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable String id) throws java.io.IOException {
        var path = backups.download(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .contentLength(java.nio.file.Files.size(path))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(path.getFileName().toString())
                                .build()
                                .toString())
                .body(new FileSystemResource(path));
    }

    @DeleteMapping("/backups/{id}")
    public ApiResponse<Void> delete(@PathVariable String id) {
        backups.delete(id);
        return ApiResponse.<Void>builder().build();
    }

    /** Tải file ZIP sao lưu lên theo từng mảnh (thân request là byte thô, tối đa 16MB/mảnh). */
    @PostMapping(
            value = "/storage-restore/chunks",
            consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ApiResponse<Long> uploadRestoreChunk(
            @RequestParam String uploadId,
            @RequestParam long offset,
            jakarta.servlet.http.HttpServletRequest request)
            throws java.io.IOException {
        return ApiResponse.<Long>builder()
                .result(restore.appendChunk(uploadId, offset, request.getInputStream()))
                .build();
    }

    @PostMapping("/storage-restore")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<StorageRestoreService.Status> startRestore(
            @RequestBody @Valid RestoreRequest request) {
        return ApiResponse.<StorageRestoreService.Status>builder()
                .result(restore.start(request.uploadId(), request.mode(), request.dryRun()))
                .build();
    }

    @GetMapping("/storage-restore")
    public ApiResponse<StorageRestoreService.Status> restoreStatus() {
        return ApiResponse.<StorageRestoreService.Status>builder().result(restore.status()).build();
    }

    @GetMapping("/audit")
    public ApiResponse<PageResponse<AdminAuditEvent>> audit(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.<PageResponse<AdminAuditEvent>>builder()
                .result(
                        PageResponse.from(
                                audit.search(
                                        action == null ? "" : action.trim(),
                                        keyword == null ? "" : keyword.trim(),
                                        PageRequest.of(
                                                Math.max(0, page),
                                                Math.clamp(size, 1, 100),
                                                Sort.by("createdAt").descending()))))
                .build();
    }
}
