package fit.iuh.innovation.service.form.support;

import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.MarkerDocumentService;
import fit.iuh.shared.service.storage.FileStorageService;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Đổi đồng tác giả thì tạo lại các file biểu mẫu đã điền của sáng kiến (mục 9). Dữ liệu đã nhập giữ
 * nguyên (ô của từng tác giả gắn theo id tác giả). Tác giả mới có dòng trống; người nộp vào form
 * nhập thêm khi sửa. Tạo lại ở chế độ nháp (không strict) nên ô thiếu không chặn.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InnovationDocumentRefresher {
    private final InnovationRepository innovations;
    private final GeneratedDocumentRepository documents;
    private final MarkerDocumentService markerDocuments;
    private final FileStorageService storage;
    private final tools.jackson.databind.ObjectMapper mapper;

    /**
     * @return số file được tạo lại
     */
    @Transactional
    public int refreshIfAuthorsChanged(String innovationId) {
        Innovation innovation = innovations.findById(innovationId).orElse(null);
        if (innovation == null) return 0;
        int refreshed = 0;
        for (GeneratedDocument old : documents.findByInnovationId(innovationId)) {
            if (old.getFormTemplate() == null
                    || old.getTemplateVersion() == null
                    || old.getInputValuesJson() == null) continue;
            try {
                var saved =
                        markerDocuments.savedInputOf(
                                old); // lấy lại dữ liệu nguồn: danh sách tác giả hiện tại
                if (Objects.equals(bindings(storedContext(old)), bindings(saved.context())))
                    continue;
                markerDocuments.generate(
                        old.getFormTemplate().getId(),
                        old.getTemplateVersion().getId(),
                        saved.values(),
                        "blank",
                        innovation,
                        saved.context(),
                        false);
                documents.delete(old);
                for (String key : new String[] {old.getDocxFilePath(), old.getPdfFilePath()}) {
                    if (key == null) continue;
                    try {
                        storage.delete(key);
                    } catch (RuntimeException e) {
                        log.warn("Không xoá được file cũ {}", key, e);
                    }
                }
                refreshed++;
            } catch (RuntimeException e) { // một biểu mẫu lỗi không chặn việc lưu sáng kiến
                log.warn(
                        "Không tạo lại được văn bản {} của sáng kiến {}: {}",
                        old.getId(),
                        innovationId,
                        e.getMessage());
            }
        }
        return refreshed;
    }

    private SourceContext storedContext(GeneratedDocument document) {
        if (document.getSourceContextJson() == null) return null;
        try {
            return mapper.readValue(document.getSourceContextJson(), SourceContext.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Map<String, List<String>> bindings(SourceContext context) {
        return context == null || context.rowBindings() == null ? Map.of() : context.rowBindings();
    }
}
