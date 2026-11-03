package fit.iuh.shared.service.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;

/**
 * Abstraction for file storage operations.
 * Currently implemented with local filesystem; designed to allow future S3 migration
 * by swapping the implementation without changing the service layer.
 */
public interface FileStorageService {

    /**
     * Store a file in the given subdirectory under the base storage path.
     *
     * @param file         the uploaded file
     * @param subDirectory relative path under the base storage directory (e.g. "templates/round-id/template-id")
     * @param fileName     target filename (e.g. "template.docx")
     * @return the relative path from storage base to the saved file
     */
    String store(MultipartFile file, String subDirectory, String fileName);

    /**
     * Store a file from an InputStream.
     *
     * @param inputStream  the input stream of the file content
     * @param subDirectory relative path under the base storage directory
     * @param fileName     target filename
     * @return the relative path from storage base to the saved file
     */
    String store(java.io.InputStream inputStream, String subDirectory, String fileName);

    /**
     * Load a file as a Spring Resource for download/streaming.
     *
     * @param relativePath relative path from the storage base directory
     * @return the file as a Resource
     */
    Resource loadAsResource(String relativePath);

    /**
     * Delete a file from storage.
     *
     * @param relativePath relative path from the storage base directory
     */
    void delete(String relativePath);

    /**
     * Resolve a relative path to its absolute filesystem path.
     * <p>
     * <b>NOTE:</b> Not supported by MinIO implementation — throws
     * {@link UnsupportedOperationException}. Callers should use
     * {@link #loadAsResource(String)} or {@link #getPresignedUrl(String, int)} instead.
     *
     * @param relativePath relative path from the storage base directory
     * @return the absolute Path (local filesystem only)
     */
    Path getFullPath(String relativePath);

    /**
     * Generate a time-limited presigned URL for direct client download.
     * <p>
     * For MinIO, returns a signed S3-compatible URL valid for {@code expiryMinutes}.
     * For local storage, returns the relative path unchanged (no signing).
     *
     * @param objectKey     the storage object key / relative path
     * @param expiryMinutes how long the URL should remain valid
     * @return a URL string the client can use to download the file
     */
    String getPresignedUrl(String objectKey, int expiryMinutes);
}

