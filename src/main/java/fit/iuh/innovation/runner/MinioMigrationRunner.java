package fit.iuh.innovation.runner;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.shared.service.storage.FileStorageService;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Component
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

    @Override
    public void run(String... args) {
        if (!enabled) {
            log.info("MinIO migration skipped (migration.minio.enabled=false).");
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
            if (d.getPdfFilePath() != null)  migrated += migrateFile(basePath, d.getPdfFilePath());
        }

        log.info("=== MinIO migration complete: {} file(s) uploaded ===", migrated);
    }

    private int migrateFile(Path basePath, String objectKey) {
        // Skip if already in MinIO (idempotent)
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
            minioClient.statObject(StatObjectArgs.builder().bucket(bucket).object(objectKey).build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
