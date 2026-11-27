package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.runner.EvaluationDataResetRunner;
import fit.iuh.evaluation.service.EvaluationDevService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.test-tools.enabled", havingValue = "true")
@RequestMapping("/api/ees/v1/dev")
@org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "EES - Dev Utilities", description = "Tiện ích reset data và seed dữ liệu thử nghiệm quy trình")
public class EvaluationDevController {

    EvaluationDataResetRunner resetRunner;
    EvaluationDevService devService;
    jakarta.persistence.EntityManager entityManager;
    javax.sql.DataSource dataSource;

    /** Giao diện hỏi để hiện nút dữ liệu thử nghiệm; khi tắt cờ, cả controller không tồn tại → 404 → ẩn nút. */
    @GetMapping("/status")
    public ApiResponse<java.util.Map<String, Boolean>> status() {
        return ApiResponse.<java.util.Map<String, Boolean>>builder().result(java.util.Map.of("enabled", true)).build();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN')")
    @PostMapping("/run-flyway-migration")
    @Operation(summary = "Thực thi Flyway migration (áp dụng các migration mới)")
    public ApiResponse<Object> runFlywayMigration() {
        try {
            org.flywaydb.core.Flyway flyway = org.flywaydb.core.Flyway.configure()
                    .dataSource(dataSource)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .load();
            var result = flyway.migrate();
            return ApiResponse.builder()
                    .result(Map.of(
                            "success", result.success,
                            "migrationsExecuted", result.migrationsExecuted,
                            "initialSchemaVersion", String.valueOf(result.initialSchemaVersion),
                            "targetSchemaVersion", String.valueOf(result.targetSchemaVersion)
                    ))
                    .build();
        } catch (Exception e) {
            return ApiResponse.builder().result("Lỗi thực thi Flyway: " + e.getMessage()).build();
        }
    }


    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN')")
    @GetMapping("/flyway-history")
    @Operation(summary = "Xem lịch sử các migration đã chạy của Flyway")
    public ApiResponse<Object> getFlywayHistory() {
        try {
            var history = entityManager.createNativeQuery(
                    "SELECT installed_rank, version, description, type, script, success, installed_on FROM flyway_schema_history ORDER BY installed_rank"
            ).getResultList();
            return ApiResponse.builder().result(history).build();
        } catch (Exception e) {
            return ApiResponse.builder().result("Lỗi hoặc chưa có bảng flyway_schema_history: " + e.getMessage()).build();
        }
    }


    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN')")
    @GetMapping("/users-summary")
    @Operation(summary = "Xem tổng quan danh sách user đang có trên database")
    public ApiResponse<Object> getUsersSummary() {
        return ApiResponse.builder()
                .result(resetRunner.getUsersSummary())
                .build();
    }

    // giảng viên đang kê khai bấm "Tạo dữ liệu khoa" để có hồ sơ của những người còn lại
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','BI_THU_CHI_BO','GIANG_VIEN')")
    @PostMapping("/seed-declarations")
    @Operation(summary = "Tạo dữ liệu khoa: từng viên chức còn lại kê khai & nộp qua đúng luồng như tự nhập (chạy dưới tài khoản của họ)")
    public ApiResponse<String> seedDeclarations(@RequestParam(defaultValue = "CNTT") String departmentCodes,
                                                @RequestParam(required = false) String periodId) {
        return ApiResponse.<String>builder().result(devService.seedDeclarations(departmentCodes, periodId)).build();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','BI_THU_CHI_BO')")
    @PostMapping("/seed-department-evaluations")
    @Operation(summary = "Tự động sinh và nộp hồ sơ kê khai cho toàn bộ viên chức trong Khoa (gồm 9 LĐTT, 3 ứng viên CSTĐCS có sáng kiến Mẫu 06)")
    public ApiResponse<String> seedDepartmentEvaluations(
            @RequestParam(required = false, defaultValue = "CNTT") String departmentCode,
            @RequestParam(required = false) String periodId
    ) {
        String msg = devService.seedDepartmentEvaluations(departmentCode, periodId);
        return ApiResponse.<String>builder().result(msg).build();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','BI_THU_CHI_BO')")
    @PostMapping("/seed-party-reviews")
    @Operation(summary = "Tự động hoàn thành nhận xét Chi bộ Đảng (Mẫu 03) cho tất cả Đảng viên")
    public ApiResponse<String> seedPartyReviews(
            @RequestParam(required = false, defaultValue = "CB_CNTT") String partyCellCode,
            @RequestParam(required = false) String periodId
    ) {
        String msg = devService.seedPartyReviews(partyCellCode, periodId);
        return ApiResponse.<String>builder().result(msg).build();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','BI_THU_CHI_BO')")
    @PostMapping("/seed-unit-voting")
    @Operation(summary = "Tự động điền dữ liệu cuộc họp đơn vị và kết quả bỏ phiếu kín CSTĐCS trong trần 15%")
    public ApiResponse<String> seedUnitVoting(
            @RequestParam(required = false, defaultValue = "CNTT") String departmentCode,
            @RequestParam(required = false) String periodId
    ) {
        String msg = devService.seedUnitVotingAndMeeting(departmentCode, periodId);
        return ApiResponse.<String>builder().result(msg).build();
    }

    @PostMapping("/reset-my-evaluation")
    @Operation(summary = "Mở khóa hồ sơ cá nhân về trạng thái Bản nháp (DRAFT) để người dùng thử nghiệm chỉnh sửa và nộp lại")
    public ApiResponse<String> resetMyEvaluation(
            @RequestParam(required = false) String personalId,
            @RequestParam(required = false) String periodId
    ) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String actorPersonalId = auth.getName();
        if (personalId != null && !personalId.isBlank() && !personalId.equals(actorPersonalId)) {
            // only system admins may reopen someone else's submitted dossier
            boolean admin = auth.getAuthorities().stream().anyMatch(a ->
                    a.getAuthority().equals("ROLE_ADMIN"));
            if (!admin) throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED);
            actorPersonalId = personalId;
        }
        String msg = devService.resetMyEvaluationDraft(actorPersonalId, periodId);
        return ApiResponse.<String>builder().result(msg).build();
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA','BI_THU_CHI_BO')")
    @GetMapping("/department-summary")
    @Operation(summary = "Xem tóm tắt số liệu hồ sơ đã nộp của đơn vị")
    public ApiResponse<Map<String, Object>> getDepartmentSummary(
            @RequestParam(required = false, defaultValue = "CNTT") String departmentCode,
            @RequestParam(required = false) String periodId
    ) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(devService.getDepartmentSeedSummary(departmentCode, periodId))
                .build();
    }
}
