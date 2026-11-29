package fit.iuh.evaluation.archive;

import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.impl.EmulationDossierServiceImpl;
import fit.iuh.evaluation.storage.EvaluationFileStorage;
import fit.iuh.evaluation.template.EesDocumentRenderer;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.signature.SignatureStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Bộ hồ sơ đơn vị đã nộp (C2): lúc Ký nộp chỉ chốt dữ liệu của từng tài liệu (vài KB, một request); file Word tạo khi có
 * người mở lần đầu rồi lưu lại. Không tạo hàng loạt file trên server hay trình duyệt.
 */
public interface DossierSnapshotService {
    /**
     * Một tài liệu trang gửi lên. kind FORM: code = mã chức năng (MAU_01, MAU_03, MAU_06_CSTDCS, MAU_07_DON_VI…);
     * kind SUPPLEMENT: templateId = mẫu bổ sung. values: giá trị như khi xuất file; ảnh chữ ký dạng "asset:&lt;id&gt;".
     */
    public record Item(String archiveKey, String kind, String code, String templateId, Map<String, Object> values,
                       SourceContext context, String fileName) {}

    /** assets: id → data URL ảnh chữ ký (mỗi ảnh gửi một lần). */
    public record Request(List<Item> items, Map<String, String> assets) {}

    /** Một tài liệu không chốt được: mã, tên tài liệu, lý do kèm người cần xử lý. */
    public record Failure(String archiveKey, String document, String message) {}

    /** keys: mọi mã đã chốt của hồ sơ; skipped: mã chưa có mẫu V3 (trang tự lưu file như trước); failed: tài liệu lỗi (các tài liệu khác vẫn chốt). */
    public record Result(List<String> keys, List<String> skipped, List<Failure> failed) {}

    public record Document(byte[] bytes, String fileName) {}

    Result snapshot(String dossierId, Request request);
    List<String> keys(String dossierId);
    Document document(String dossierId, String archiveKey);
}
