package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.exception.*;
import java.io.*;
import java.util.*;
import org.springframework.transaction.support.*;

/**
 * Điền biểu mẫu v3 thành văn bản: xem trước, tạo chính thức (lưu file + giá trị), điền lại, và đọc
 * lại giá trị đã lưu. Dữ liệu nguồn (sáng kiến, tác giả, điểm…) được lấy qua {@link
 * TemplateSourceResolver}.
 */
public interface MarkerDocumentService {
    /**
     * Giá trị đã lưu của một văn bản (hoặc rỗng khi chưa tạo), kèm phiên bản biểu mẫu, ngữ cảnh
     * nguồn và cảnh báo khi lấy dữ liệu nguồn.
     */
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

    /** Gắn bộ lấy dữ liệu nguồn (setter để tránh vòng phụ thuộc giữa các bean). */
    void setSourceResolver(TemplateSourceResolver resolver);

    /** Giá trị để mở lại biểu mẫu: của văn bản đã tạo nếu có, kèm dữ liệu nguồn mới nhất. */
    SavedInput readInput(String templateId, String documentId);

    /** Người gọi phải kiểm tra quyền truy cập văn bản này trong chính transaction đọc. */
    SavedInput savedInputOf(GeneratedDocument document);

    /**
     * Điền từ giá trị đã chốt (bộ hồ sơ đã nộp): không lấy lại dữ liệu nguồn, trường tính toán vẫn
     * tính lại như lúc chốt.
     */
    byte[] previewFrozen(String templateId, String versionId, Map<String, Object> values);

    /** "Xem trước": văn bản đã điền như khi tạo chính thức, nhưng không lưu văn bản nào. */
    byte[] preview(String templateId, String versionId, Map<String, Object> values);

    /** Tạo chính thức văn bản cho sáng kiến (kiểm tra đầy đủ), lưu giá trị và file. */
    GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation);

    /** Như trên, với ngữ cảnh nguồn cho trước. */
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

    /** Điền thử biểu mẫu (không gắn sáng kiến, không lưu văn bản). */
    DocumentGenerateResponse generateForTest(
            String templateId, String versionId, Map<String, Object> values, String missingPolicy);

    /** Xem trước văn bản trong một ngữ cảnh nguồn cho trước; không lưu gì. */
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

    /** Ngữ cảnh nguồn (đợt, khoa, sáng kiến…) đã dùng khi tạo văn bản. */
    fit.iuh.innovation.dto.request.form.SourceContext contextOf(GeneratedDocument document);

    /** Biểu mẫu của văn bản có ô lấy dữ liệu nguồn không (khi đó văn bản có thể cần điền lại). */
    boolean dynamic(GeneratedDocument document);

    /** File DOCX hiện tại của văn bản đã tạo. */
    org.springframework.core.io.Resource currentOutput(GeneratedDocument document);

    /** Lấy dữ liệu nguồn cho biểu mẫu, gộp với giá trị đã nhập. */
    TemplateSourceResolver.Resolved resolve(
            String templateId,
            String versionId,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context);

    /**
     * Tạo văn bản trong một ngữ cảnh nguồn cho trước (không gắn sáng kiến cụ thể, vd. danh sách của
     * đợt).
     */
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
