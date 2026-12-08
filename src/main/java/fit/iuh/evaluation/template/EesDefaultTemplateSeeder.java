package fit.iuh.evaluation.template;

import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.FormTemplateService;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.stream.Stream;

/**
 * Mỗi lần khởi động: mọi chức năng đánh giá viên chức / thi đua phải có một mẫu V3 dùng được.
 * <ul>
 *   <li>chưa có mẫu (kể cả kho MinIO mới, chưa có file gắn mẫu) → dựng từ bộ biểu mẫu gốc (template/evaluation/defaults),
 *       tải file lên MinIO và gắn vào chức năng;</li>
 *   <li>mẫu đang gắn đã bị xoá hoặc thiếu file trên MinIO (DB chép từ máy khác) → dựng lại như trên; mẫu thiếu file do hệ
 *       thống dựng thì xoá bản hỏng, mẫu người dùng soạn thì giữ nguyên bản ghi;</li>
 *   <li>mẫu đầy đủ → giữ nguyên (mẫu người dùng soạn không bao giờ bị thay).</li>
 * </ul>
 * EES_SEED_DEFAULT_TEMPLATES: auto (mặc định) · replace (dựng lại cả mẫu hệ thống đang dùng tốt) · false (tắt).
 * Lỗi của một chức năng hay của MinIO chỉ ghi log, không chặn khởi động.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EesDefaultTemplateSeeder implements ApplicationRunner {
    static final String SYSTEM = "system";

    private final EesDataCatalog catalog;
    private final EesDefaultTemplates defaults;
    private final FormTemplateRepository templates;
    private final TemplateVersionRepository versions;
    private final FormTemplateService templateService;
    private final FileStorageService storage;

    @Value("${app.ees.seed-default-templates:auto}")
    private String mode;

    /** Phân hệ Đánh giá viên chức tạm ngưng (2026-12-08): không dựng lại mẫu EES đã xoá (V2_83). */
    @Value("${ees.enabled:false}")
    private boolean eesEnabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!eesEnabled || "false".equalsIgnoreCase(mode)) { log.info("EES default templates: disabled"); return; }
        var context = SecurityContextHolder.getContext();
        var previous = context.getAuthentication();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(SYSTEM, null, AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        int created = 0, kept = 0, failed = 0;
        try {
            for (var slot : catalog.catalog().slots()) {
                try {
                    if (ensure(slot.code())) created++; else kept++;
                } catch (RuntimeException e) {
                    failed++;
                    log.error("EES default template {} failed: {}", slot.code(), e.getMessage());
                }
            }
        } finally {
            context.setAuthentication(previous);
        }
        log.info("EES default templates: {} created, {} kept, {} failed", created, kept, failed);
    }

    /** true: đã dựng (và tải lên MinIO) mẫu mới cho chức năng. */
    boolean ensure(String code) {
        String current = defaults.boundId(code);
        var existing = current == null ? null : templates.findById(current).orElse(null);
        boolean usable = existing != null && filesPresent(current);
        boolean ours = existing != null && SYSTEM.equals(existing.getCreatedBy());
        if (usable && !("replace".equalsIgnoreCase(mode) && ours)) {
            log.info("EES default template {}: in use, kept", code);
            return false;
        }
        if (ours) templateService.deleteTemplate(current); // bản hệ thống hỏng / dựng lại: bỏ bản cũ
        else if (existing != null) log.warn("EES default template {}: template {} has missing files, kept; a default one is bound instead", code, current);
        defaults.create(code, true);
        return true;
    }

    /** File gốc và file biên dịch của phiên bản mới nhất có trên kho (MinIO). */
    private boolean filesPresent(String templateId) {
        var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElse(null);
        if (version == null) return false;
        return Stream.of(version.getCompiledFilePath(), version.getOriginalFilePath()).allMatch(path -> {
            if (path == null) return false;
            try {
                return storage.loadAsResource(path).contentLength() > 0;
            } catch (Exception missing) {
                return false;
            }
        });
    }
}
