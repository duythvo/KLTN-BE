package fit.iuh.shared.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Cấu hình lưu trữ file, đọc từ application.yaml dưới tiền tố "storage".
 *
 * <p>Môi trường phát triển (Windows): base-path = ./storage (tính từ thư mục dự án). Môi trường
 * thật (Linux): base-path = /opt/kltn-storage hoặc một điểm mount khác.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    /** Thư mục gốc chứa mọi file. */
    private String basePath = "./storage";

    /** Thư mục con chứa biểu mẫu .docx tải lên. */
    private String templatesDir = "templates";

    /** Thư mục con chứa văn bản đã tạo. */
    private String generatedDir = "generated";

    /** Dung lượng file tối đa (byte, mặc định 10MB). */
    private long maxFileSize = 10_485_760L;

    /** URL frontend công khai, dùng cho link đính kèm lâu dài trong văn bản Word đã tạo. */
    private String publicAppUrl = "http://localhost:5173";
}
