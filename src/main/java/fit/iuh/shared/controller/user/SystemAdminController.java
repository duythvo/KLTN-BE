package fit.iuh.shared.controller.user;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.service.admin.SystemBackupService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.*;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor @RequestMapping("/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG')")
public class SystemAdminController {
    private final SystemBackupService backups;
    private final AdminAuditRepository audit;
    public record BackupRequest(@NotNull SystemBackup.Type type, @Size(max = 500) String description) {}

    @GetMapping("/backups")
    public ApiResponse<PageResponse<SystemBackup>> list(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size,
                                                        @RequestParam(required = false) SystemBackup.Type type,
                                                        @RequestParam(required = false) SystemBackup.Status status,
                                                        @RequestParam(required = false) String keyword) {
        return ApiResponse.<PageResponse<SystemBackup>>builder().result(PageResponse.from(backups.list(page, size, type, status, keyword))).build();
    }
    @PostMapping("/backups") @ResponseStatus(HttpStatus.ACCEPTED)
    public ApiResponse<SystemBackup> create(@RequestBody @Valid BackupRequest request) {
        return ApiResponse.<SystemBackup>builder().result(backups.create(request.type(), request.description())).build();
    }
    @GetMapping("/backups/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable String id) throws java.io.IOException {
        var path = backups.download(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip"))
                .contentLength(java.nio.file.Files.size(path))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(path.getFileName().toString()).build().toString())
                .body(new FileSystemResource(path));
    }
    @DeleteMapping("/backups/{id}")
    public ApiResponse<Void> delete(@PathVariable String id) {
        backups.delete(id);
        return ApiResponse.<Void>builder().build();
    }
    @GetMapping("/audit")
    public ApiResponse<PageResponse<AdminAuditEvent>> audit(@RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size,
                                                           @RequestParam(required = false) String action,
                                                           @RequestParam(required = false) String keyword) {
        return ApiResponse.<PageResponse<AdminAuditEvent>>builder().result(PageResponse.from(audit.search(
                action == null ? "" : action.trim(), keyword == null ? "" : keyword.trim(),
                PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100), Sort.by("createdAt").descending())))).build();
    }
}
