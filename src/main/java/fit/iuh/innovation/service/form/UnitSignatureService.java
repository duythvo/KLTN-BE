package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.*;

/**
 * Trưởng đơn vị (mọi QTV khoa của khoa tác giả) ký xác nhận Mẫu 2 hàng loạt sau khi Khoa duyệt bài
 * (2026-12-15). Ô ký của trưởng đơn vị là ô chữ ký có {@code signer.kind = UNIT_ROLE} hoặc {@code
 * fillStep >= 2}; tác giả không điền ô này. Ký = điền lại văn bản với ảnh chữ ký (chữ ký hồ sơ hoặc
 * vẽ tay), lưu lịch sử ký và báo tác giả.
 */
public interface UnitSignatureService {

    /** Một văn bản chờ ký / đã ký của đơn vị. */
    record Row(
            String documentId,
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            String roundId,
            String roundName,
            String status,
            String signerName,
            Date signedAt) {}

    /** Một lần ký: văn bản, ô chữ ký, người ký, cách ký và thời điểm. */
    record HistoryItem(
            String documentId,
            String documentName,
            String fieldName,
            String signerName,
            String method,
            Date signedAt) {}

    /** Số văn bản đã ký. */
    record SignResult(int signed) {}

    /**
     * Văn bản chờ ký (signed=false) hoặc đã ký (signed=true) của khoa người gọi; ADMIN xem mọi
     * khoa.
     */
    List<Row> list(boolean signed, String roundId, String q);

    /** Ký nhiều văn bản một lần. signature trống: dùng chữ ký trong hồ sơ của người ký. */
    SignResult sign(List<String> documentIds, String signature);

    /** Lịch sử ký văn bản của một sáng kiến (cho dòng thời gian trang chi tiết). */
    List<HistoryItem> history(String innovationId);

    /** Ô chữ ký của trưởng đơn vị (người ký theo vai trò đơn vị, hoặc ô điền ở bước 2 trở đi). */
    static boolean isUnitSignature(MarkerFieldSchema f) {
        return f != null
                && "signature".equals(f.type())
                && ((f.signer() != null && "UNIT_ROLE".equals(f.signer().kind()))
                        || (f.fillStep() != null && f.fillStep() >= 2));
    }
}
