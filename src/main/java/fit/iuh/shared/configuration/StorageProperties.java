package fit.iuh.shared.configuration;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for file storage.
 * Reads from application.yaml under the "storage" prefix.
 * <p>
 * On development (Windows): base-path = ./storage (relative to project root)
 * On production (Linux):    base-path = /opt/kltn-storage or another mount point
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    /** Base directory for all stored files */
    private String basePath = "./storage";

    /** Subdirectory for uploaded .docx templates */
    private String templatesDir = "templates";

    /** Subdirectory for generated output documents */
    private String generatedDir = "generated";

    /** Maximum allowed file size in bytes (default: 10MB) */
    private long maxFileSize = 10_485_760L;

    /** Public frontend URL used by durable attachment links inside generated Word documents. */
    private String publicAppUrl = "http://localhost:5173";
}
