package fit.iuh.shared.service.storage;

import java.nio.file.Path;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Lớp trừu tượng cho thao tác lưu file. Có bản cài đặt trên hệ thống file local và MinIO; đổi bản
 * cài đặt không cần sửa tầng service.
 */
public interface FileStorageService {

    /**
     * Lưu file vào thư mục con dưới thư mục gốc của kho.
     *
     * @param file file tải lên
     * @param subDirectory đường dẫn tương đối dưới thư mục gốc (vd.
     *     "templates/round-id/template-id")
     * @param fileName tên file đích (vd. "template.docx")
     * @return đường dẫn tương đối từ thư mục gốc tới file đã lưu
     */
    String store(MultipartFile file, String subDirectory, String fileName);

    /**
     * Lưu file từ InputStream.
     *
     * @param inputStream luồng nội dung file
     * @param subDirectory đường dẫn tương đối dưới thư mục gốc
     * @param fileName tên file đích
     * @return đường dẫn tương đối từ thư mục gốc tới file đã lưu
     */
    String store(java.io.InputStream inputStream, String subDirectory, String fileName);

    /**
     * Đọc file dạng Spring Resource để tải về / stream.
     *
     * @param relativePath đường dẫn tương đối từ thư mục gốc
     * @return file dạng Resource
     */
    Resource loadAsResource(String relativePath);

    /**
     * Xóa file khỏi kho.
     *
     * @param relativePath đường dẫn tương đối từ thư mục gốc
     */
    void delete(String relativePath);

    /**
     * Đổi đường dẫn tương đối thành đường dẫn tuyệt đối trên hệ thống file.
     *
     * <p><b>LƯU Ý:</b> bản MinIO không hỗ trợ — ném {@link UnsupportedOperationException}. Hãy dùng
     * {@link #loadAsResource(String)} hoặc {@link #getPresignedUrl(String, int)}.
     *
     * @param relativePath đường dẫn tương đối từ thư mục gốc
     * @return Path tuyệt đối (chỉ với lưu trữ local)
     */
    Path getFullPath(String relativePath);

    /**
     * Tạo URL ký sẵn có thời hạn để client tải trực tiếp.
     *
     * <p>MinIO: trả về URL ký kiểu S3, hiệu lực {@code expiryMinutes} phút. Lưu trữ local: trả
     * nguyên đường dẫn tương đối (không ký).
     *
     * @param objectKey khóa đối tượng / đường dẫn tương đối
     * @param expiryMinutes thời gian URL còn hiệu lực
     * @return URL client dùng để tải file
     */
    String getPresignedUrl(String objectKey, int expiryMinutes);
}
