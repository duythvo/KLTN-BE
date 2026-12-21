package fit.iuh.shared.service.storage.impl;

import fit.iuh.shared.configuration.MinioProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import io.minio.*;
import io.minio.http.Method;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Lưu file trên MinIO (kho đối tượng tương thích S3). */
@Service
@ConditionalOnProperty(name = "storage.provider", havingValue = "minio", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class MinioFileStorageServiceImpl implements FileStorageService {

    private final MinioClient minioClient;
    private final MinioProperties minioProperties;

    @Override
    public String store(MultipartFile file, String subDirectory, String fileName) {
        try {
            return store(file.getInputStream(), subDirectory, fileName);
        } catch (IOException e) {
            log.error("Failed to read upload stream from MultipartFile", e);
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }
    }

    @Override
    public String store(InputStream inputStream, String subDirectory, String fileName) {
        String objectKey = subDirectory.isEmpty() ? fileName : subDirectory + "/" + fileName;
        try {
            byte[] bytes = inputStream.readAllBytes();
            ensureBucketExistsInternal();

            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(minioProperties.getBucketName())
                            .object(objectKey)
                            .stream(new java.io.ByteArrayInputStream(bytes), bytes.length, -1)
                            .build());
            log.info("Stored object in MinIO: {} ({} bytes)", objectKey, bytes.length);
            return objectKey;
        } catch (Exception e) {
            log.error(
                    "MinIO upload failed for key '{}': {} [Endpoint: {}]. Ensure MinIO container is running (docker-compose up -d minio) or set storage.provider=local in application.yaml.",
                    objectKey,
                    e.getMessage(),
                    minioProperties.getEndpoint(),
                    e);
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }
    }

    private void ensureBucketExistsInternal() {
        try {
            boolean exists =
                    minioClient.bucketExists(
                            BucketExistsArgs.builder()
                                    .bucket(minioProperties.getBucketName())
                                    .build());
            if (!exists) {
                minioClient.makeBucket(
                        MakeBucketArgs.builder().bucket(minioProperties.getBucketName()).build());
                log.info("Created missing MinIO bucket: {}", minioProperties.getBucketName());
            }
        } catch (Exception e) {
            log.warn(
                    "Could not check/create MinIO bucket '{}': {}",
                    minioProperties.getBucketName(),
                    e.getMessage());
        }
    }

    @Override
    public Resource loadAsResource(String relativePath) {
        try (GetObjectResponse response =
                minioClient.getObject(
                        GetObjectArgs.builder()
                                .bucket(minioProperties.getBucketName())
                                .object(relativePath)
                                .build())) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = response.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return new ByteArrayResource(buffer.toByteArray());
        } catch (io.minio.errors.ErrorResponseException e) {
            // file chưa có (vd. mẫu biểu chưa gắn) là trường hợp bình thường,
            // nơi gọi tự xử lý — không in stack trace
            if ("NoSuchKey".equals(e.errorResponse().code()))
                log.warn("MinIO object not found: {}", relativePath);
            else log.error("MinIO download failed: {}", relativePath, e);
            throw new AppException(ErrorCode.MINIO_OBJECT_NOT_FOUND);
        } catch (Exception e) {
            log.error("MinIO download failed: {}", relativePath, e);
            throw new AppException(ErrorCode.MINIO_OBJECT_NOT_FOUND);
        }
    }

    @Override
    public void delete(String relativePath) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(minioProperties.getBucketName())
                            .object(relativePath)
                            .build());
            log.info("Deleted object: {}", relativePath);
        } catch (Exception e) {
            log.warn("MinIO delete failed (ignored): {}", relativePath, e);
        }
    }

    @Override
    public Path getFullPath(String relativePath) {
        throw new UnsupportedOperationException(
                "getFullPath() is not supported for MinIO storage. Use loadAsResource() instead.");
    }

    @Override
    public String getPresignedUrl(String objectKey, int expiryMinutes) {
        try {
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(minioProperties.getBucketName())
                            .object(objectKey)
                            .expiry(expiryMinutes, TimeUnit.MINUTES)
                            .build());
        } catch (Exception e) {
            log.error("Failed to generate presigned URL for: {}", objectKey, e);
            throw new AppException(ErrorCode.MINIO_PRESIGN_FAILED);
        }
    }
}
