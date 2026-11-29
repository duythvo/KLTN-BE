package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.InnovationDecision;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** File PDF của quyết định (mục thư viện hoặc bản sao trong đợt). Bản sao của đợt dùng chung file với quyết định nguồn. */
public interface DecisionFileService {
    public record StoredFile(Resource resource, String name) {}

    String upload(String decisionId, MultipartFile file);
    void remove(String decisionId);
    StoredFile download(String decisionId);
}
