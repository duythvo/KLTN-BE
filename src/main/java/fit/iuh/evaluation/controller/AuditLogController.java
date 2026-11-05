package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.audit.AuditLog;
import fit.iuh.evaluation.audit.AuditLogService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ees/v1/audit-logs")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Audit Logs", description = "Tra cứu nhật ký kiểm toán")
public class AuditLogController {

    AuditLogService auditLogService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy danh sách nhật ký kiểm toán có phân trang và bộ lọc")
    public ApiResponse<Page<AuditLog>> getAuditLogs(
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) String actorId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<Page<AuditLog>>builder()
                .result(auditLogService.getAuditLogs(actionType, actorId, status, pageable))
                .build();
    }
}
