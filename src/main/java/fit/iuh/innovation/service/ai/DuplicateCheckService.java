package fit.iuh.innovation.service.ai;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.event.AiEvents;
import java.util.*;

/**
 * AI tìm sáng kiến tương tự (Phase 19, rút gọn 2026-12-13): sau khi nộp / sửa, chờ 10 giây yên (gộp
 * các lần sửa liên tiếp) rồi gửi nội dung sang KLTN-AI, lưu 3 sáng kiến giống nhất. AI không kết
 * luận trùng, không gửi thông báo; lỗi AI không ảnh hưởng nghiệp vụ.
 */
public interface DuplicateCheckService {

    /**
     * BE dừng khi bài đang chờ / đang chạy → dòng PENDING còn trong DB: đưa lại vào hàng chờ, kẻo
     * kẹt "Đang tìm".
     */
    void restorePending();

    /** Sau khi lưu sáng kiến (sau commit): đưa vào hàng chờ kiểm tra trùng. */
    void onChanged(AiEvents.InnovationChanged e);

    /** Sáng kiến bị xóa: bỏ khỏi hàng chờ và xóa khỏi kho đối chiếu của AI. */
    void onDeleted(AiEvents.InnovationDeleted e);

    /**
     * Đồng bộ đêm (2 giờ, sau khi công bố đợt lúc 0 giờ): AI kéo lại kho; sáng kiến còn trong kho
     * chưa có kết quả DONE → kiểm tra lại.
     */
    void nightly();

    /** Kiểm tra lại theo yêu cầu (nút trên trang chi tiết) — vẫn qua giới hạn lần / ngày. */
    void request(String innovationId);

    /**
     * Chạy kiểm tra cho các bài trong hàng chờ đã "yên" đủ lâu (không bị sửa tiếp), bài nộp trước
     * chạy trước: bài nộp sau chỉ thấy bài nộp trước khi bài đó đã vào kho.
     */
    void drain();

    /** Nội dung bản nháp gửi AI (so sánh / giải thích / kiểm tra nháp). */
    Map<String, Object> draftPayload(String innovationId);

    /**
     * Kiểm tra bản nháp (tác giả, trước khi nộp): chạy ngay, không lưu kết quả, AI không ghi kho.
     */
    Map<String, Object> checkDraft(String innovationId, String userId);

    /**
     * Kết quả lưu lúc kiểm tra có thể đã cũ → lọc theo trạng thái hiện tại rồi giữ SHOWN bài: bỏ
     * bài đã xoá, nháp, bị Khoa / Trường từ chối, chưa công nhận mà đợt đã công bố. Gắn theo người
     * xem: recognized, sameRound, mine, sameAuthor, canCompare (bài cùng đợt chưa công nhận: chỉ
     * tác giả bài đó hoặc người có quyền đọc nó — không phải tác giả bài đang xem — mới so sánh;
     * không so được thì bỏ cả tên khoa, chỉ còn tên bài).
     */
    Map<String, Object> annotate(String innovationId, Map<String, Object> r);

    /**
     * Bản nháp chỉ so được với bài đã công nhận hoặc bài của chính người xem (bài cùng đợt của
     * người khác: không xem nội dung).
     */
    boolean draftComparable(String otherId);

    /** Đợt đã công bố (gọi trong transaction: đọc các giai đoạn của đợt). */
    List<String> expiredRounds();

    /**
     * Nội dung gửi AI: tên, mô tả, các ô văn bản người dùng tự nhập. Không gửi "Dữ liệu hệ thống"
     * (tên, email tác giả…).
     */
    Map<String, Object> payload(Innovation idea);
}
