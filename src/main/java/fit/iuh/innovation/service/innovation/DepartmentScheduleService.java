package fit.iuh.innovation.service.innovation;

import java.time.LocalDate;
import java.util.List;

/**
 * Lịch con cấp khoa trong một đợt: Nộp ở khoa → Chấm ở khoa. Khoa tự đặt trong khung QLKH, tự
 * chuyển giai đoạn, gia hạn (nộp trễ vẫn nộp được; bài trễ tự vào hội đồng khoa đang chấm) và kết
 * thúc chấm để chuyển bài đạt lên Trường.
 */
public interface DepartmentScheduleService {

    /** Giai đoạn hiện tại của khoa trong đợt (tính theo lịch khoa và hôm nay). */
    enum Stage {
        NOT_STARTED,
        SUBMISSION,
        SUBMISSION_AND_SCORING,
        SCORING,
        FINISHED
    }

    /**
     * Lịch của một khoa: {@code custom} = khoa có lịch riêng; khung QLKH ({@code
     * frameStart..frameEnd}); số hội đồng khoa đang hoạt động.
     */
    record View(
            String departmentId,
            String departmentName,
            boolean custom,
            LocalDate submissionStart,
            LocalDate submissionEnd,
            LocalDate scoringStart,
            LocalDate scoringEnd,
            Stage stage,
            LocalDate frameStart,
            LocalDate frameEnd,
            int activeCouncils) {}

    /** Bốn mốc lịch khoa: mở / đóng Nộp, mở / đóng Chấm. */
    record Request(
            LocalDate submissionStart,
            LocalDate submissionEnd,
            LocalDate scoringStart,
            LocalDate scoringEnd) {}

    /** Gia hạn: ngày kết thúc Nộp / Chấm mới (không gửi thì giữ nguyên). */
    record ExtendRequest(LocalDate submissionEnd, LocalDate scoringEnd) {}

    /** Kết quả kết thúc Chấm: lịch mới và số sáng kiến đã chốt. */
    record FinishResult(View schedule, int settled) {}

    // ── đọc ──────────────────────────────────────────────────────────────────

    /**
     * Lịch của các khoa trong đợt: Admin / QLKH thấy mọi khoa, quản trị khoa chỉ thấy khoa mình.
     */
    List<View> list(String roundId);

    /** Lịch của một khoa (chỉ khoa mình nếu không phải Admin / QLKH). */
    View get(String roundId, String departmentId);

    /** Chuyển sang Chấm điểm ngay hôm nay: đóng Nộp (từ hôm qua), mở Chấm từ hôm nay. */
    View advance(String roundId, String departmentId);

    /**
     * Gia hạn: chỉ lùi hạn Nộp / hạn Chấm (nộp trễ khi đang chấm thì bài tự vào hội đồng khoa đang
     * mở).
     */
    View extend(String roundId, String departmentId, ExtendRequest request);

    /**
     * Kết thúc Chấm của khoa hôm nay: chốt kết quả theo phiếu đã có, bài đạt chuyển lên cấp Trường.
     */
    FinishResult finishScoring(String roundId, String departmentId);

    /** Bỏ lịch riêng: khoa quay về theo lịch đợt. */
    View reset(String roundId, String departmentId);

    /** Đặt / sửa lịch riêng của khoa (đợt phải đang hoạt động, lịch nằm trong khung QLKH). */
    View save(String roundId, String departmentId, Request request);
}
