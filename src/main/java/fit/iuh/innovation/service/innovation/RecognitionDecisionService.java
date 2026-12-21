package fit.iuh.innovation.service.innovation;

import java.time.LocalDate;
import java.util.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Công bố sáng kiến: QLKH chọn nhiều sáng kiến Trường đã duyệt của một đợt, nhập số quyết định,
 * ngày ký và file PDF đã ký — chỉ khi đó các sáng kiến mới chuyển "Đã công nhận" (không còn tự công
 * bố khi tới giai đoạn Công bố).
 */
public interface RecognitionDecisionService {

    /** Sáng kiến Trường đã duyệt, đang chờ có quyết định công nhận. */
    record Pending(
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            String roundId,
            String roundName) {}

    /** Một sáng kiến trong quyết định công nhận. */
    record Item(
            String innovationId, String innovationName, String authorName, String departmentName) {}

    /** Một quyết định công nhận đã ban hành và các sáng kiến của nó. */
    record View(
            String id,
            String roundId,
            String roundName,
            String decisionNumber,
            LocalDate issuedDate,
            String fileName,
            String createdBy,
            Date createdAt,
            List<Item> innovations) {}

    /** File PDF quyết định để tải về. */
    record StoredFile(org.springframework.core.io.Resource resource, String name) {}

    /** Sáng kiến Trường đã duyệt, chưa có quyết định công bố (lọc theo đợt nếu có). */
    List<Pending> pending(String roundId);

    /** q: tìm theo tên sáng kiến, tác giả hoặc khoa (không phân biệt hoa thường). */
    List<Pending> pending(String roundId, String q);

    /** Các quyết định công nhận (lọc theo đợt nếu có). */
    List<View> list(String roundId);

    /** q: tìm theo số quyết định hoặc tên / tác giả / khoa của sáng kiến trong quyết định. */
    List<View> list(String roundId, String q);

    /** File PDF của một quyết định công nhận. */
    StoredFile download(String id);

    /**
     * Ban hành quyết định công nhận: các sáng kiến được chọn chuyển sang "Đã công nhận".
     *
     * <p>Kiểm tra: có số quyết định (≤ 100 ký tự, không trùng trong năm), ngày ký không sau hôm
     * nay, có file PDF, ít nhất một sáng kiến; mỗi sáng kiến thuộc đợt, đủ điều kiện và chưa có
     * quyết định. Báo tác giả / đồng tác giả và cập nhật kho đối chiếu AI.
     */
    View publish(
            String roundId,
            String decisionNumber,
            LocalDate issuedDate,
            List<String> innovationIds,
            MultipartFile file);
}
