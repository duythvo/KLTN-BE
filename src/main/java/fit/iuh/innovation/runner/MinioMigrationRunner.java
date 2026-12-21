package fit.iuh.innovation.runner;

import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.service.storage.FileStorageService;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.ListObjectsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.messages.Item;
import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Chép file sang MinIO đang dùng (minio.*), chạy TRƯỚC EesDefaultTemplateSeeder để mẫu đã cấu hình
 * (và file gắn mẫu templates/evaluation/forms/*.v3.json) có sẵn, không bị dựng lại từ bộ gốc.
 *
 * <ul>
 *   <li>MIGRATION_MINIO_SOURCE_ENDPOINT có giá trị → chép y nguyên mọi object của MinIO cũ (ghi đè
 *       object khác nội dung);
 *   <li>ngược lại → chép file mẫu / tài liệu từ ổ đĩa local (storage.base-path) như trước.
 * </ul>
 *
 * Bật bằng MIGRATION_MINIO_ENABLED=true; chạy lại nhiều lần không sao (object đã giống thì bỏ qua).
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class MinioMigrationRunner implements CommandLineRunner {

    private final FormTemplateRepository formTemplateRepository;
    private final GeneratedDocumentRepository generatedDocumentRepository;
    private final FileStorageService fileStorageService;
    private final StorageProperties storageProperties;
    private final MinioClient minioClient;

    @Value("${minio.bucket-name}")
    private String bucket;

    @Value("${migration.minio.enabled:false}")
    private boolean enabled;

    @Value("${migration.minio.source.endpoint:}")
    private String sourceEndpoint;

    @Value("${migration.minio.source.access-key:}")
    private String sourceAccessKey;

    @Value("${migration.minio.source.secret-key:}")
    private String sourceSecretKey;

    @Value("${migration.minio.source.bucket:}")
    private String sourceBucket;

    @Override
    public void run(String... args) {
        if (!enabled) {
            log.info("MinIO migration skipped (migration.minio.enabled=false).");
            return;
        }
        if (!sourceEndpoint.isBlank()) {
            copyFromMinio();
            return;
        }
        log.info("=== Starting MinIO migration from local storage ===");

        Path basePath = Paths.get(storageProperties.getBasePath()).toAbsolutePath().normalize();

        List<FormTemplate> templates = formTemplateRepository.findAll();
        int migrated = 0;
        for (FormTemplate t : templates) {
            if (t.getTemplateFilePath() != null) {
                migrated += migrateFile(basePath, t.getTemplateFilePath());
            }
        }

        List<GeneratedDocument> docs = generatedDocumentRepository.findAll();
        for (GeneratedDocument d : docs) {
            if (d.getDocxFilePath() != null) migrated += migrateFile(basePath, d.getDocxFilePath());
            if (d.getPdfFilePath() != null) migrated += migrateFile(basePath, d.getPdfFilePath());
        }

        log.info("=== MinIO migration complete: {} file(s) uploaded ===", migrated);
    }

    /** MinIO cũ → MinIO đang dùng: mọi object, giữ nguyên khoá và Content-Type. */
    private void copyFromMinio() {
        String from = sourceBucket.isBlank() ? bucket : sourceBucket;
        log.info("=== Copying MinIO {}/{} → current bucket {} ===", sourceEndpoint, from, bucket);
        MinioClient source =
                MinioClient.builder()
                        .endpoint(sourceEndpoint)
                        .credentials(sourceAccessKey, sourceSecretKey)
                        .build();
        int copied = 0, same = 0, failed = 0;
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            for (var result :
                    source.listObjects(
                            ListObjectsArgs.builder().bucket(from).recursive(true).build())) {
                Item item = result.get();
                if (item.isDir()) continue;
                String key = item.objectName();
                try {
                    if (sameInTarget(key, item)) {
                        same++;
                        continue;
                    }
                    StatObjectResponse stat =
                            source.statObject(
                                    StatObjectArgs.builder().bucket(from).object(key).build());
                    try (var in =
                            source.getObject(
                                    GetObjectArgs.builder().bucket(from).object(key).build())) {
                        minioClient.putObject(
                                PutObjectArgs.builder().bucket(bucket).object(key).stream(
                                                in, stat.size(), -1)
                                        .contentType(stat.contentType())
                                        .build());
                    }
                    copied++;
                } catch (Exception e) {
                    failed++;
                    log.error("Failed to copy {}: {}", key, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("MinIO copy aborted: {}", e.getMessage(), e);
        }
        log.info(
                "=== MinIO copy complete: {} copied, {} already identical, {} failed ===",
                copied,
                same,
                failed);
    }

    private boolean sameInTarget(String key, Item item) {
        try {
            var target =
                    minioClient.statObject(
                            StatObjectArgs.builder().bucket(bucket).object(key).build());
            return target.size() == item.size()
                    && target.etag().equals(item.etag().replace("\"", ""));
        } catch (Exception missing) {
            return false;
        }
    }

    private int migrateFile(Path basePath, String objectKey) {
        // Bỏ qua nếu đã có trong MinIO (idempotent)
        if (existsInMinio(objectKey)) {
            log.debug("Already in MinIO, skipping: {}", objectKey);
            return 0;
        }
        File localFile = basePath.resolve(objectKey).toFile();
        if (!localFile.exists()) {
            log.warn("Local file not found, skipping: {}", localFile.getAbsolutePath());
            return 0;
        }
        try (FileInputStream fis = new FileInputStream(localFile)) {
            fileStorageService.store(fis, "", objectKey);
            log.info("Migrated: {}", objectKey);
            return 1;
        } catch (Exception e) {
            log.error("Failed to migrate: {}", objectKey, e);
            return 0;
        }
    }

    private boolean existsInMinio(String objectKey) {
        try {
            minioClient.statObject(
                    StatObjectArgs.builder().bucket(bucket).object(objectKey).build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
