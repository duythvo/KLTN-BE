package fit.iuh.evaluation.policy;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Nguồn duy nhất cho quy tắc "ai được làm gì, đến khi nào" với hồ sơ tự đánh giá cá nhân.
 *
 * <pre>
 *  GĐ1 Kê khai        | GĐ2 Chi bộ nhận xét + Trưởng ĐV duyệt | GĐ3 Họp bình xét (bỏ phiếu)
 *  start ── personalDeadline ──────────── reviewDeadline ──────────── unitDeadline
 * </pre>
 * <ul>
 *   <li>Hồ sơ nháp: sửa / nộp đến hạn cá nhân.</li>
 *   <li>Hồ sơ bị trả về: sửa / nộp lại đến hạn duyệt (nộp đúng hạn trước đó, không bị phạt vì yêu cầu sửa).</li>
 *   <li>Chi bộ nhận xét, trưởng đơn vị duyệt / trả về: đến hạn duyệt. Sau mốc này danh sách bình xét bị chốt.</li>
 * </ul>
 * Không phụ thuộc thời gian máy người dùng: backend tính và trả cờ {@code editable} cho frontend.
 */
public final class DossierWindowPolicy {

    private DossierWindowPolicy() {
    }

    /** Hạn duyệt hồ sơ; đợt cũ chưa có mốc thì dùng hạn đơn vị. */
    public static Date reviewDeadline(EvaluationPeriod period) {
        if (period == null) return null;
        return period.getReviewDeadline() != null ? period.getReviewDeadline() : period.getUnitDeadline();
    }

    public static boolean isPersonalWindowOpen(EvaluationPeriod period, Date now) {
        return isOpen(period) && before(now, period.getPersonalDeadline());
    }

    /** Còn trong thời gian chi bộ nhận xét / đơn vị duyệt / trả về (danh sách chưa chốt). */
    public static boolean isReviewWindowOpen(EvaluationPeriod period, Date now) {
        return isOpen(period) && before(now, reviewDeadline(period));
    }

    /** Danh sách bình xét đã chốt (qua hạn duyệt) — được phép họp, bỏ phiếu. */
    public static boolean isListFrozen(EvaluationPeriod period, Date now) {
        Date d = reviewDeadline(period);
        return d == null || !now.before(d); // đợt không có mốc: không chặn họp
    }

    /** Giai đoạn bình xét (họp, thư ký, biên bản, tập thể, tổng hợp) chỉ bắt đầu khi danh sách đã chốt; null nếu đã tới. */
    public static String meetingNotStartedReason(EvaluationPeriod period, Date now) {
        return isListFrozen(period, now) ? null
                : "Chưa tới giai đoạn bình xét thi đua (bắt đầu từ " + format(reviewDeadline(period)) + ").";
    }

    /** Lý do hồ sơ không sửa / nộp được; null nếu được phép. */
    public static String editLockReason(EvaluationPeriod period, PersonalEvaluationStatus status, Date now) {
        if (period == null) return "Không tìm thấy đợt đánh giá.";
        if (period.getStatus() != PeriodStatus.OPEN) return "Đợt đánh giá hiện không ở trạng thái mở.";
        PersonalEvaluationStatus st = status != null ? status : PersonalEvaluationStatus.DRAFT;
        if (st == PersonalEvaluationStatus.RETURNED) {
            return before(now, reviewDeadline(period)) ? null
                    : "Đã quá hạn nộp lại hồ sơ bị trả về (" + format(reviewDeadline(period)) + "), danh sách bình xét đã chốt.";
        }
        if (st == PersonalEvaluationStatus.DRAFT) {
            return before(now, period.getPersonalDeadline()) ? null
                    : "Đã hết hạn nộp hồ sơ cá nhân (" + format(period.getPersonalDeadline()) + ").";
        }
        return "Hồ sơ đã nộp, không thể chỉnh sửa.";
    }

    /** Lý do không được nhận xét / duyệt / trả về; null nếu được phép. */
    public static String reviewLockReason(EvaluationPeriod period, Date now) {
        if (period == null) return "Không tìm thấy đợt đánh giá.";
        if (period.getStatus() != PeriodStatus.OPEN) return "Đợt đánh giá hiện không ở trạng thái mở.";
        if (!before(now, reviewDeadline(period))) {
            return "Đã qua hạn duyệt hồ sơ (" + format(reviewDeadline(period)) + "), danh sách bình xét đã chốt.";
        }
        return null;
    }

    public static String format(Date d) {
        if (d == null) return "—";
        SimpleDateFormat f = new SimpleDateFormat("HH:mm dd/MM/yyyy");
        f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh")); // luôn giờ Việt Nam, kể cả khi máy chủ chạy UTC
        return f.format(d);
    }

    private static boolean isOpen(EvaluationPeriod period) {
        return period != null && period.getStatus() == PeriodStatus.OPEN;
    }

    /** Không có mốc = không giới hạn. */
    private static boolean before(Date now, Date deadline) {
        return deadline == null || now.before(deadline);
    }
}
