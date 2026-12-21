package fit.iuh.shared.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Cấu hình kho lưu trữ đối tượng MinIO, đọc từ application.yaml dưới tiền tố "minio".
 *
 * <pre>
 * minio:
 *   endpoint:    http://localhost:9000
 *   access-key:  minioadmin
 *   secret-key:  minioadmin123
 *   bucket-name: kltn-docs
 * </pre>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "minio")
public class MinioProperties {

    /** URL máy chủ MinIO (vd. http://localhost:9000). */
    private String endpoint;

    /** Access key (tài khoản root MinIO hoặc khóa IAM). */
    private String accessKey;

    /** Secret key (mật khẩu root MinIO hoặc secret IAM). */
    private String secretKey;

    /** Bucket chứa mọi file biểu mẫu và văn bản đã tạo. */
    private String bucketName;
}
