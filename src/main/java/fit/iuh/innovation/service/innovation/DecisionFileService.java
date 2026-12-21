package fit.iuh.innovation.service.innovation;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * File PDF của quyết định (mục thư viện hoặc bản sao trong đợt). Bản sao của đợt dùng chung file
 * với quyết định nguồn.
 */
public interface DecisionFileService {
    /** File PDF và tên hiển thị khi tải về. */
    public record StoredFile(Resource resource, String name) {}

    String upload(String decisionId, MultipartFile file);

    void remove(String decisionId);

    StoredFile download(String decisionId);
}
