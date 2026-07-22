package fit.iuh.service.storage;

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
     *
     * @param relativePath relative path from the storage base directory
     * @return the absolute Path
     */
    Path getFullPath(String relativePath);
}
