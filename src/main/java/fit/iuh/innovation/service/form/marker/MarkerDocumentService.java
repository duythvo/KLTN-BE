package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.shared.exception.*;
import java.io.*;
import java.util.*;
import org.springframework.transaction.support.*;

public interface MarkerDocumentService {
    public record SavedInput(
            String templateId,
            fit.iuh.innovation.dto.response.form.TemplateVersionInfo version,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context,
            java.util.List<TemplateSourceResolver.Issue> warnings) {
        public SavedInput(
                String templateId,
                fit.iuh.innovation.dto.response.form.TemplateVersionInfo version,
                Map<String, Object> values) {
            this(templateId, version, values, null, List.of());
        }
    }

    void setSourceResolver(TemplateSourceResolver resolver);

    SavedInput readInput(String templateId, String documentId);

    /** The caller must authorize access to this document inside its read transaction. */
    SavedInput savedInputOf(GeneratedDocument document);

    /**
     * Điền từ giá trị đã chốt (bộ hồ sơ đã nộp): không lấy lại dữ liệu nguồn, trường tính toán vẫn
     * tính lại như lúc chốt.
     */
    byte[] previewFrozen(String templateId, String versionId, Map<String, Object> values);

    /**
     * "Xem trước": the filled document as it would be generated, without saving a generated
     * document.
     */
    byte[] preview(String templateId, String versionId, Map<String, Object> values);

    GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation);

    GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation,
            fit.iuh.innovation.dto.request.form.SourceContext context);

    /**
     * strict=false: bản nháp — bỏ qua lỗi ô tính toán / nguồn dữ liệu bắt buộc, vẫn lưu giá trị và
     * file.
     */
    GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation,
            fit.iuh.innovation.dto.request.form.SourceContext context,
            boolean strict);

    DocumentGenerateResponse generateForTest(
            String templateId, String versionId, Map<String, Object> values, String missingPolicy);

    byte[] preview(
            String templateId,
            String versionId,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context);

    /**
     * Giá trị đã lưu của tài liệu phải đủ ô bắt buộc và hợp lệ như lúc tạo chính thức (dùng khi nộp
     * hồ sơ); thiếu → MarkerTemplateValidationException.
     */
    void requireComplete(GeneratedDocument document);

    fit.iuh.innovation.dto.request.form.SourceContext contextOf(GeneratedDocument document);

    boolean dynamic(GeneratedDocument document);

    org.springframework.core.io.Resource currentOutput(GeneratedDocument document);

    TemplateSourceResolver.Resolved resolve(
            String templateId,
            String versionId,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context);

    DocumentGenerateResponse generateForContext(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            fit.iuh.innovation.dto.request.form.SourceContext context);

    /**
     * Điền lại văn bản đã tạo với giá trị đã lưu + {@code extra} (vd. chữ ký trưởng đơn vị ở bước
     * 2): giữ nguyên giá trị đã chốt, ghi file DOCX mới vào cùng bản ghi (giữ id), file cũ xoá sau
     * khi commit. Người gọi tự kiểm tra quyền.
     */
    default void refill(
            fit.iuh.innovation.entity.GeneratedDocument document, Map<String, Object> extra) {
        throw new UnsupportedOperationException();
    }
}
