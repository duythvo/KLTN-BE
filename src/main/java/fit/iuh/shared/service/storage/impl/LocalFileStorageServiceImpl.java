package fit.iuh.shared.service.storage.impl;

import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** Lưu file trên hệ thống file local (chặn path traversal). */
@Service
@ConditionalOnProperty(name = "storage.provider", havingValue = "local", matchIfMissing = false)
@RequiredArgsConstructor
@Slf4j
public class LocalFileStorageServiceImpl implements FileStorageService {

    private final StorageProperties storageProperties;
    private Path basePath;

    /** Tạo thư mục gốc của kho khi ứng dụng khởi động (nếu chưa có). */
    @PostConstruct
    public void init() {
        this.basePath = Paths.get(storageProperties.getBasePath()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(basePath);
            Files.createDirectories(basePath.resolve(storageProperties.getTemplatesDir()));
            Files.createDirectories(basePath.resolve(storageProperties.getGeneratedDir()));
            log.info("Storage initialized at: {}", basePath);
        } catch (IOException e) {
            log.error("Could not initialize storage directory at: {}", basePath, e);
            throw new RuntimeException("Could not initialize storage directory", e);
        }
    }

    @Override
    public String store(MultipartFile file, String subDirectory, String fileName) {
        try {
            return store(file.getInputStream(), subDirectory, fileName);
        } catch (IOException e) {
            log.error("Failed to read upload stream", e);
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    @Override
    public String store(java.io.InputStream inputStream, String subDirectory, String fileName) {
        try {
            if (inputStream == null) {
                throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
            }
            if (fileName.contains("..")) {
                throw new AppException(
                        ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED); // chặn path traversal cơ bản
            }

            Path targetLocation = this.basePath.resolve(subDirectory).normalize();
            Files.createDirectories(targetLocation);

            Path targetPath = targetLocation.resolve(fileName).normalize();

            // Kiểm tra bảo mật: đường dẫn sau khi resolve vẫn phải nằm trong thư mục gốc
            if (!targetPath.startsWith(basePath)) {
                throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
            }

            Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            log.info("File stored: {}", targetPath);

            // Trả về đường dẫn tương đối từ thư mục gốc
            return basePath.relativize(targetPath).toString().replace("\\", "/");
        } catch (IOException e) {
            log.error("Failed to store file: {}", fileName, e);
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    @Override
    public Resource loadAsResource(String relativePath) {
        try {
            Path filePath = basePath.resolve(relativePath).normalize();

            // Kiểm tra bảo mật
            if (!filePath.startsWith(basePath)) {
                throw new AppException(ErrorCode.DOCUMENT_NOT_FOUND);
            }

            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new AppException(ErrorCode.DOCUMENT_NOT_FOUND);
            }
        } catch (MalformedURLException e) {
            log.error("Failed to load file: {}", relativePath, e);
            throw new AppException(ErrorCode.DOCUMENT_NOT_FOUND);
        }
    }

    @Override
    public void delete(String relativePath) {
        try {
            Path filePath = basePath.resolve(relativePath).normalize();

            // Kiểm tra bảo mật
            if (!filePath.startsWith(basePath)) {
                return;
            }

            Files.deleteIfExists(filePath);
            log.info("File deleted: {}", filePath);
        } catch (IOException e) {
            log.warn("Failed to delete file: {}", relativePath, e);
        }
    }

    @Override
    public Path getFullPath(String relativePath) {
        return basePath.resolve(relativePath).normalize();
    }

    @Override
    public String getPresignedUrl(String objectKey, int expiryMinutes) {
        // Lưu trữ local không có URL ký sẵn — trả đường dẫn tương đối thay thế
        return objectKey;
    }
}
