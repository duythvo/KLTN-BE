package fit.iuh.shared.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Cấu hình sao lưu hệ thống (thư mục lưu, lệnh pg_dump…), đọc từ application.yaml. */
@Component
@ConfigurationProperties(prefix = "admin.backup")
@Getter
@Setter
public class BackupProperties {
    private String directory = "./backups";
    private String pgDump = "pg_dump";
    private java.util.List<String> commandPrefix = java.util.List.of();
    private int timeoutSeconds = 600;
}
