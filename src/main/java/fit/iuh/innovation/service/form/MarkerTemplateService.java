package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse;
import fit.iuh.innovation.dto.response.form.TemplateVersionInfo;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Lưu biểu mẫu v3 từ trình soạn Word: mỗi lần lưu là một phiên bản mới gồm file gốc (original),
 * file đã biên dịch (compiled, có content control) và schema trường.
 */
public interface MarkerTemplateService {
    /** Gắn bộ lấy dữ liệu nguồn (setter để tránh vòng phụ thuộc giữa các bean). */
    void setSourceResolver(TemplateSourceResolver resolver);

    /** Tạo biểu mẫu mới với phiên bản đầu tiên. */
    MarkerTemplateUploadResponse create(
            MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled);

    /** Thêm phiên bản mới cho biểu mẫu đã có. */
    MarkerTemplateUploadResponse addVersion(
            String templateId,
            MarkerTemplateUploadRequest request,
            MultipartFile original,
            MultipartFile compiled);

    /**
     * Sao chép phiên bản mới nhất của biểu mẫu sang đợt đích hoặc thư viện ({@code "library"} /
     * rỗng: tên thêm "(Bản sao)").
     */
    MarkerTemplateUploadResponse cloneTemplate(String sourceId, String targetRoundId);

    /** Các phiên bản của biểu mẫu, mới nhất trước. */
    List<TemplateVersionInfo> listVersions(String templateId);

    /**
     * ETag của file {@code original} / {@code compiled} (null nếu không phải v3) để trình duyệt
     * cache.
     */
    String etag(String templateId, String versionId, String kind);

    /** Tải file {@code original} hoặc {@code compiled} của một phiên bản v3. */
    Resource download(String templateId, String versionId, String kind);
}
