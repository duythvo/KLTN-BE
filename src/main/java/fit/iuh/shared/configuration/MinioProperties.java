package fit.iuh.shared.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Typed configuration properties for MinIO object storage.
 * Reads from application.yaml under the "minio" prefix.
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

    /** MinIO server endpoint URL (e.g. http://localhost:9000) */
    private String endpoint;

    /** Access key (MinIO root user or IAM key) */
    private String accessKey;

    /** Secret key (MinIO root password or IAM secret) */
    private String secretKey;

    /** The bucket where all template and generated files are stored */
    private String bucketName;
}
