package fit.iuh.innovation.service.council.support;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * Quy tắc lịch làm việc của Hội đồng (pure, không phụ thuộc Spring để dễ unit test).
 *
 * <p>Bất biến: tồn tại một giai đoạn SCORING của đợt, cùng cấp hội đồng (KHOA/TRUONG), sao cho
 * {@code phase.startDate <= council.startDate <= council.endDate <= phase.endDate}.
 *
 * <p>Ngày được hiểu là ngày lịch (UTC, bao gồm cả 2 đầu) — cùng quy ước với {@link
 * InnovationSchedule}. Giai đoạn được tra cứu theo (đợt, loại SCORING, cấp) thay vì lưu FK, vì khi
 * sửa đợt các bản ghi giai đoạn bị xóa và tạo lại (FK sẽ gãy).
 */
public final class CouncilSchedule {
    private CouncilSchedule() {}

    /** Khoảng ngày [start, end] bao gồm 2 đầu. */
    public record Window(LocalDate start, LocalDate end) {
        public Window {
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(end, "end");
        }

        /** Khoảng này có nằm trọn trong [{@code from}, {@code to}] không. */
        public boolean within(LocalDate from, LocalDate to) {
            return !start.isBefore(from) && !end.isAfter(to);
        }

        /** Ngày bắt đầu dưới dạng {@link Date} (0 giờ UTC) để lưu vào entity. */
        public Date startDate() {
            return toDate(start);
        }

        /** Ngày kết thúc dưới dạng {@link Date} (0 giờ UTC) để lưu vào entity. */
        public Date endDate() {
            return toDate(end);
        }

        /** Mốc instant cuối ngày kết thúc — đồng bộ sang cột finish_at cũ. */
        public Date finishAt() {
            return new Date(toDate(end.plusDays(1)).getTime() - 1);
        }
    }

    /** Khoảng ngày của một giai đoạn chấm (nội bộ). */
    private record Span(LocalDate start, LocalDate end) {}

    // ── Giải quyết lịch khi tạo / cập nhật ──────────────────────────────────

    /**
     * Xác định lịch làm việc hợp lệ cho hội đồng.
     *
     * @param requestedStart startDate người dùng gửi (có thể null)
     * @param requestedEnd endDate người dùng gửi (có thể null)
     * @param legacyFinishAt finishAt (API cũ) — dùng làm endDate nếu endDate không gửi
     * @param current lịch hiện tại (khi cập nhật), null khi tạo mới / hội đồng cũ chưa có lịch
     * @return lịch đã chuẩn hóa, luôn thỏa bất biến
     */
    public static Window resolve(
            InnovationRound round,
            ReviewCouncilLevelEnum level,
            Date requestedStart,
            Date requestedEnd,
            Date legacyFinishAt,
            Window current,
            LocalDate today) {
        return resolve(
                round, level, null, requestedStart, requestedEnd, legacyFinishAt, current, today);
    }

    /**
     * Như trên; hội đồng Khoa của khoa có lịch riêng thì lịch hội đồng nằm trong cửa sổ Chấm của
     * khoa.
     */
    public static Window resolve(
            InnovationRound round,
            ReviewCouncilLevelEnum level,
            String departmentId,
            Date requestedStart,
            Date requestedEnd,
            Date legacyFinishAt,
            Window current,
            LocalDate today) {
        List<Span> phases = scoringSpans(round, level, departmentId);
        if (phases.isEmpty()) {
            throw new AppException(ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND);
        }

        LocalDate start =
                requestedStart != null
                        ? day(requestedStart)
                        : current != null ? current.start() : null;
        LocalDate end =
                requestedEnd != null
                        ? day(requestedEnd)
                        : legacyFinishAt != null
                                ? day(legacyFinishAt)
                                : current != null ? current.end() : null;

        // Thiếu 1 hoặc 2 đầu → mặc định theo giai đoạn chấm phù hợp nhất
        // (tương thích client cũ chỉ gửi finishAt).
        if (start == null || end == null) {
            Span phase = pickDefaultPhase(phases, start, end, today);
            if (start == null) start = phase.start();
            if (end == null) end = phase.end();
        }

        if (start.isAfter(end)) {
            throw new AppException(ErrorCode.COUNCIL_SCHEDULE_INVALID);
        }
        if (end.isBefore(today)) {
            throw new AppException(ErrorCode.COUNCIL_FINISH_AT_INVALID);
        }

        Window window = new Window(start, end);
        if (!fitsAny(phases, window)) {
            throw new AppException(ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE);
        }
        return window;
    }

    // ── Kiểm tra khi đợt sáng kiến đổi giai đoạn (gia hạn / rút ngắn) ───────────

    /** Lịch của hội đồng có còn nằm trong giai đoạn chấm (theo danh sách phase mới) hay không. */
    public static boolean fitsPhaseRequests(
            Collection<InnovationPhaseRequest> phases,
            ReviewCouncilLevelEnum level,
            Window window) {
        if (phases == null || level == null || window == null) {
            return window == null; // hội đồng cũ chưa có lịch: không ràng buộc
        }
        List<Span> spans =
                phases.stream()
                        .filter(Objects::nonNull)
                        .filter(
                                p ->
                                        p.phaseTypeEnum() == PhaseTypeEnum.SCORING
                                                && p.reviewCouncilLevel() == level)
                        .filter(p -> p.startDate() != null && p.endDate() != null)
                        .map(p -> new Span(day(p.startDate()), day(p.endDate())))
                        .toList();
        return fitsAny(spans, window);
    }

    // ── Kiểm tra ngày làm việc khi chấm điểm ──────────────────────────────────

    /**
     * Hôm nay có nằm trong lịch làm việc của hội đồng không (hội đồng cũ chưa có lịch → luôn true).
     */
    public static boolean isWorkingDay(Council council, LocalDate today) {
        Window w = windowOf(council);
        return w == null || (!today.isBefore(w.start()) && !today.isAfter(w.end()));
    }

    /**
     * Chặn thao tác chấm ngoài lịch làm việc của hội đồng.
     *
     * @throws AppException {@code COUNCIL_OUTSIDE_WORKING_SCHEDULE} khi hôm nay nằm ngoài lịch
     */
    public static void requireWorkingDay(Council council, LocalDate today) {
        if (!isWorkingDay(council, today)) {
            throw new AppException(ErrorCode.COUNCIL_OUTSIDE_WORKING_SCHEDULE);
        }
    }

    /** Lịch hiện tại của hội đồng, null nếu là hội đồng cũ chưa đủ start/end. */
    public static Window windowOf(Council council) {
        if (council == null || council.getStartDate() == null || council.getEndDate() == null) {
            return null;
        }
        return new Window(day(council.getStartDate()), day(council.getEndDate()));
    }

    // ── Nội bộ ─────────────────────────────────────────────────────────────

    /**
     * Các giai đoạn Chấm áp dụng cho hội đồng, sắp theo ngày bắt đầu.
     *
     * <p>Hội đồng cấp Khoa mà khoa có lịch riêng thì chỉ dùng cửa sổ Chấm của khoa đó; còn lại dùng
     * các giai đoạn SCORING cùng cấp của đợt.
     */
    private static List<Span> scoringSpans(
            InnovationRound round, ReviewCouncilLevelEnum level, String departmentId) {
        var own =
                level == ReviewCouncilLevelEnum.KHOA && round != null
                        ? round.scheduleOf(departmentId)
                        : null;
        if (own != null) return List.of(new Span(own.getScoringStart(), own.getScoringEnd()));
        if (round == null || level == null || round.getInnovationPhases() == null) {
            return List.of();
        }
        return round.getInnovationPhases().stream()
                .filter(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.SCORING
                                        && p.getReviewCouncilLevel() == level)
                .filter(p -> p.getStartDate() != null && p.getEndDate() != null)
                .sorted(Comparator.comparing(InnovationPhase::getStartDate))
                .map(p -> new Span(day(p.getStartDate()), day(p.getEndDate())))
                .toList();
    }

    /** Lịch hội đồng nằm trọn trong ít nhất một giai đoạn. */
    private static boolean fitsAny(List<Span> phases, Window window) {
        return phases.stream().anyMatch(p -> window.within(p.start(), p.end()));
    }

    /**
     * Chọn giai đoạn mặc định: giai đoạn chứa đầu mút đã biết; nếu không có, giai đoạn đầu tiên
     * chưa kết thúc tính đến hôm nay; cuối cùng là giai đoạn sau cùng.
     */
    private static Span pickDefaultPhase(
            List<Span> phases, LocalDate knownStart, LocalDate knownEnd, LocalDate today) {
        LocalDate anchor = knownStart != null ? knownStart : knownEnd;
        if (anchor != null) {
            for (Span p : phases) {
                if (!anchor.isBefore(p.start()) && !anchor.isAfter(p.end())) {
                    return p;
                }
            }
        }
        return phases.stream()
                .filter(p -> !p.end().isBefore(today))
                .findFirst()
                .orElse(phases.getLast());
    }

    /** Đổi {@link Date} sang ngày lịch theo quy ước chung của {@link InnovationSchedule}. */
    private static LocalDate day(Date date) {
        return InnovationSchedule.day(date);
    }

    /** Đổi ngày lịch sang {@link Date} lúc 0 giờ UTC. */
    private static Date toDate(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneOffset.UTC).toInstant());
    }
}
