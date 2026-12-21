package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/**
 * File đính kèm trong biểu mẫu. Link lâu dài cần cả chữ ký hợp lệ của file đính kèm lẫn phiên đăng
 * nhập của ứng dụng.
 */
public interface FormAttachmentService {
    /** File đính kèm đã mở: nội dung, tên và kiểu MIME. */
    public record OpenedFile(Resource resource, String name, MediaType mediaType) {}

    /**
     * Tải file đính kèm lên (kiểm tra dung lượng, tên, loại file); trả về giá trị đã ký để lưu vào
     * ô "file".
     */
    Map<String, String> upload(MultipartFile file);

    /** Mở file đính kèm theo token đã ký (từ chối token bị sửa / giả). */
    OpenedFile open(String token);

    /**
     * Chuẩn hóa giá trị các ô "file": chỉ giữ giá trị đã ký và cấp link mới, bỏ URL client tự gửi.
     */
    Map<String, Object> resolve(List<MarkerFieldSchema> fields, Map<String, Object> input);

    /** Các file đính kèm có trong giá trị biểu mẫu đã lưu (mỗi file một lần). */
    List<Map<String, String>> collect(Object values);
}
