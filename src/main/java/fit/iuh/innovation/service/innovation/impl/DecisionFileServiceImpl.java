package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.InnovationDecision;
import fit.iuh.innovation.repository.innovation.InnovationDecisionRepository;
import fit.iuh.innovation.service.innovation.DecisionFileService;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * File PDF của quyết định (mục thư viện hoặc bản sao trong đợt). Bản sao của đợt dùng chung file
 * với quyết định nguồn.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DecisionFileServiceImpl implements DecisionFileService {
    private static final byte[] PDF_MAGIC =
            "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private final InnovationDecisionRepository decisions;
    private final FileStorageService storage;
    private final StorageProperties properties;

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_KEY, message);
    }

    private InnovationDecision decision(String id) {
        return decisions.findById(id).orElseThrow(() -> invalid("Không tìm thấy quyết định."));
    }

    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    /** Tải lên file PDF quyết định (thay file cũ nếu có). Trả về tên file đã lưu. */
    public String upload(String decisionId, MultipartFile file) {
        var d = decision(decisionId);
        byte[] bytes = readPdf(file, properties.getMaxFileSize());
        String name = cleanName(file.getOriginalFilename());
        String dir = "decisions/" + UUID.randomUUID();
        String key = storage.store(new ByteArrayInputStream(bytes), dir, name);
        String previous = d.getDecisionFilePath();
        d.setDecisionFilePath(key);
        d.setDecisionFileName(name);
        decisions.save(d);
        releaseIfUnused(previous, d.getId());
        return name;
    }

    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round"},
            allEntries = true)
    /** Gỡ file PDF khỏi quyết định. */
    public void remove(String decisionId) {
        var d = decision(decisionId);
        String previous = d.getDecisionFilePath();
        d.setDecisionFilePath(null);
        d.setDecisionFileName(null);
        decisions.save(d);
        releaseIfUnused(previous, d.getId());
    }

    /** File PDF của quyết định để tải về. */
    @Transactional(readOnly = true)
    public StoredFile download(String decisionId) {
        var d = decision(decisionId);
        if (d.getDecisionFilePath() == null || d.getDecisionFilePath().isBlank())
            throw invalid("Quyết định chưa có file PDF.");
        return new StoredFile(
                storage.loadAsResource(d.getDecisionFilePath()),
                Objects.requireNonNullElse(d.getDecisionFileName(), "quyet-dinh.pdf"));
    }

    /** Xóa file cũ khỏi kho chỉ khi không còn quyết định nào (bản sao của đợt) dùng nó. */
    private void releaseIfUnused(String path, String ownerId) {
        if (path == null
                || path.isBlank()
                || decisions.existsByDecisionFilePathAndIdNot(path, ownerId)) return;
        try {
            storage.delete(path);
        } catch (RuntimeException e) {
            log.warn("Không xóa được file quyết định cũ {}: {}", path, e.getMessage());
        }
    }

    /**
     * Đọc và kiểm tra file PDF tải lên (có, ≤ maxBytes, đuôi .pdf, chữ ký %PDF-) — dùng chung cho
     * quyết định công bố.
     */
    public static byte[] readPdf(MultipartFile file, long maxBytes) {
        if (file == null || file.isEmpty()) throw invalid("Chọn file PDF quyết định.");
        if (file.getSize() > maxBytes)
            throw invalid("File PDF vượt quá " + maxBytes / (1024 * 1024) + " MB.");
        if (!cleanName(file.getOriginalFilename())
                .toLowerCase(java.util.Locale.ROOT)
                .endsWith(".pdf")) throw invalid("Chỉ nhận file .pdf.");
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw invalid("Không đọc được file tải lên.");
        }
        if (bytes.length < PDF_MAGIC.length
                || !Arrays.equals(Arrays.copyOf(bytes, PDF_MAGIC.length), PDF_MAGIC))
            throw invalid("File không phải PDF hợp lệ.");
        return bytes;
    }

    /** Tên file an toàn để lưu / tải về (bỏ đường dẫn và ký tự không hợp lệ). */
    public static String cleanName(String original) {
        String name = Objects.requireNonNullElse(original, "quyet-dinh.pdf").replace('\\', '/');
        name =
                name.substring(name.lastIndexOf('/') + 1)
                        .replaceAll("\\p{Cntrl}", "_")
                        .replace("..", "_")
                        .strip();
        if (name.isBlank()) name = "quyet-dinh.pdf";
        if (name.length() > 180) name = name.substring(name.length() - 180);
        return name;
    }
}
