package fit.iuh.innovation.service.innovation.support;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;

/**
 * Quy tắc lịch của đợt sáng kiến: kiểm tra giai đoạn, và hôm nay đợt có cho nộp / chấm / công bố
 * không.
 *
 * <p>Quy ước ngày: ngày trong API là ngày lịch (lưu dạng 0 giờ UTC), tính cả ngày đầu và ngày cuối;
 * "hôm nay" tính theo giờ Việt Nam. Thứ tự giai đoạn bắt buộc: Nộp → Chấm cấp Khoa → Chấm cấp
 * Trường → Công bố. Khoa có lịch riêng (từ 2026-12-12) thì Nộp / Chấm cấp Khoa theo lịch của khoa,
 * nằm trong khung của đợt ({@link #facultyFrame}).
 */
public final class InnovationSchedule {
    private InnovationSchedule() {}

    /** Ngày hôm nay theo giờ Việt Nam. */
    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    /** Ngày lịch của một {@link Date} (đọc theo UTC, đúng quy ước lưu ngày). */
    public static LocalDate day(Date date) {
        return java.time.Instant.ofEpochMilli(date.getTime()).atZone(ZoneOffset.UTC).toLocalDate();
    }

    /**
     * Kiểm tra lịch đợt và danh sách giai đoạn.
     *
     * <p>Ràng buộc: đợt kết thúc sau ngày bắt đầu; mỗi giai đoạn có tên, loại, thứ tự liên tiếp từ
     * 1 (giai đoạn Chấm phải có cấp); nằm trong đợt, không chồng ngày, đúng thứ tự loại; có đủ cả 4
     * loại; tối đa một hạn chót và hạn chót / nộp trễ chỉ đặt ở giai đoạn Nộp; ngày nộp trễ sau
     * ngày kết thúc giai đoạn, không sau ngày kết thúc đợt và trước khi Chấm cấp Trường / Công bố
     * bắt đầu.
     *
     * @throws AppException mã lỗi tương ứng ràng buộc bị vi phạm
     */
    public static void validate(Date start, Date end, List<InnovationPhaseRequest> phases) {
        if (start == null || end == null || !day(end).isAfter(day(start))) {
            throw new AppException(ErrorCode.ROUND_DATES_INVALID);
        }
        if (phases == null || phases.isEmpty())
            throw new AppException(ErrorCode.ROUND_PHASES_REQUIRED);
        LocalDate previousEnd = null;
        int previousStage = -1;
        int deadlines = 0;
        for (int i = 0; i < phases.size(); i++) {
            var phase = phases.get(i);
            if (phase == null
                    || phase.name() == null
                    || phase.name().isBlank()
                    || phase.phaseTypeEnum() == null
                    || phase.phaseOrer() == null
                    || phase.phaseOrer() != i + 1
                    || (phase.phaseTypeEnum() == PhaseTypeEnum.SCORING
                            && phase.reviewCouncilLevel() == null)) {
                throw new AppException(ErrorCode.PHASE_DETAILS_INVALID);
            }
            if (phase.startDate() == null
                    || phase.endDate() == null
                    || day(phase.startDate()).isAfter(day(phase.endDate()))
                    || day(phase.startDate()).isBefore(day(start))
                    || day(phase.endDate()).isAfter(day(end))) {
                throw new AppException(ErrorCode.PHASE_DATES_INVALID);
            }
            if (previousEnd != null && !day(phase.startDate()).isAfter(previousEnd)) {
                throw new AppException(ErrorCode.PHASE_DATES_OVERLAP);
            }
            int stage =
                    switch (phase.phaseTypeEnum()) {
                        case SUBMISSION -> 0;
                        case SCORING ->
                                phase.reviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA ? 1 : 2;
                        case ANNOUNCEMENT -> 3;
                    };
            if (stage < previousStage) throw new AppException(ErrorCode.PHASE_SEQUENCE_INVALID);
            previousStage = stage;
            if (phase.isDeadline()) deadlines++;
            // Hạn chót ràng buộc và nộp trễ được chọn cùng lúc
            // (2026-12-15): khi đó hạn chót cứng là ngày "Nộp trễ đến".
            if (deadlines > 1
                    || ((phase.isDeadline() || phase.allowLateSubmission())
                            && phase.phaseTypeEnum() != PhaseTypeEnum.SUBMISSION)) {
                throw new AppException(ErrorCode.PHASE_DEADLINE_INVALID);
            }
            previousEnd = day(phase.endDate());
        }
        for (var phase : phases) {
            if (!phase.allowLateSubmission() || phase.lateSubmissionUntil() == null)
                continue; // đợt cũ: không có ngày trễ
            LocalDate late = day(phase.lateSubmissionUntil());
            if (!late.isAfter(day(phase.endDate())) || late.isAfter(day(end)))
                throw new AppException(
                        ErrorCode.PHASE_DEADLINE_INVALID,
                        "Ngày nộp trễ phải sau ngày kết thúc giai đoạn \""
                                + phase.name()
                                + "\" và không sau ngày kết thúc đợt.");
            for (var other : phases) {
                if (other.startDate() == null || late.isBefore(day(other.startDate()))) continue;
                if (other.phaseTypeEnum() == PhaseTypeEnum.ANNOUNCEMENT
                        || (other.phaseTypeEnum() == PhaseTypeEnum.SCORING
                                && other.reviewCouncilLevel() == ReviewCouncilLevelEnum.TRUONG))
                    throw new AppException(
                            ErrorCode.PHASE_DEADLINE_INVALID,
                            "Ngày nộp trễ phải trước khi bắt đầu giai đoạn \""
                                    + other.name()
                                    + "\".");
            }
        }
        var types = EnumSet.noneOf(PhaseTypeEnum.class);
        phases.forEach(p -> types.add(p.phaseTypeEnum()));
        if (!types.containsAll(EnumSet.allOf(PhaseTypeEnum.class)))
            throw new AppException(ErrorCode.ROUND_PHASES_REQUIRED);
    }

    /**
     * Mỗi giai đoạn (Nộp, Chấm Khoa, Chấm Trường, Công bố) chỉ có một lần. Chỉ kiểm tra khi tạo /
     * sửa danh sách giai đoạn, không đưa vào {@link #validate} để đợt cũ đã lỡ có giai đoạn trùng
     * vẫn chạy được.
     */
    public static void requireDistinctPhases(List<InnovationPhaseRequest> phases) {
        if (phases == null) return;
        var seen = new java.util.HashSet<String>();
        for (var p : phases) {
            if (p == null || p.phaseTypeEnum() == null) continue;
            String key =
                    p.phaseTypeEnum() == PhaseTypeEnum.SCORING
                            ? "SCORING_" + p.reviewCouncilLevel()
                            : p.phaseTypeEnum().name();
            if (!seen.add(key))
                throw new AppException(
                        ErrorCode.PHASE_SEQUENCE_INVALID,
                        "Giai đoạn \""
                                + p.name()
                                + "\" trùng loại với giai đoạn khác. Mỗi đợt chỉ có một giai đoạn Nộp hồ sơ, Chấm cấp Khoa, Chấm cấp Trường và Công bố.");
        }
    }

    /**
     * Khi tạo / sửa giai đoạn: bật nộp trễ thì phải nhập ngày "Nộp trễ đến" (đợt cũ thiếu ngày vẫn
     * chạy được).
     */
    public static void requireLateDates(List<InnovationPhaseRequest> phases) {
        if (phases == null) return;
        for (var p : phases)
            if (p != null && p.allowLateSubmission() && p.lateSubmissionUntil() == null)
                throw new AppException(
                        ErrorCode.PHASE_DEADLINE_INVALID,
                        "Nhập ngày \"Nộp trễ đến\" cho giai đoạn \"" + p.name() + "\".");
    }

    /** Lịch đã lưu của đợt có hợp lệ theo {@link #validate} không. */
    public static boolean hasValidSchedule(InnovationRound round) {
        if (round == null || round.getInnovationPhases() == null) return false;
        var phases =
                round.getInnovationPhases().stream()
                        .sorted(
                                Comparator.comparing(
                                        InnovationPhase::getPhaseOrder,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .map(
                                p ->
                                        new InnovationPhaseRequest(
                                                p.getName(),
                                                p.getPhaseType(),
                                                p.getStartDate(),
                                                p.getEndDate(),
                                                p.getDescription(),
                                                p.getReviewCouncilLevel(),
                                                p.getPhaseOrder(),
                                                p.isDeadline(),
                                                p.isAllowLateSubmission(),
                                                p.getLateSubmissionUntil()))
                        .toList();
        try {
            validate(round.getStartDate(), round.getEndDate(), phases);
            return true;
        } catch (AppException invalidSchedule) {
            return false;
        }
    }

    /** Đợt Nháp có lịch hợp lệ và hôm nay là ngày bắt đầu: job tự kích hoạt. */
    public static boolean shouldActivateToday(InnovationRound round, LocalDate today) {
        return round != null
                && round.getInnovationRoundStatus() == InnovationRoundStatus.DRAFT
                && round.getStartDate() != null
                && day(round.getStartDate()).equals(today)
                && hasValidSchedule(round);
    }

    /** Đợt đang hoạt động và hôm nay nằm trong khoảng ngày của đợt. */
    public static boolean isOpen(InnovationRound round, LocalDate today) {
        return round != null
                && round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE
                && round.getStartDate() != null
                && round.getEndDate() != null
                && !today.isBefore(day(round.getStartDate()))
                && !today.isAfter(day(round.getEndDate()));
    }

    /** Chặn nộp khi đợt không cho nộp hôm nay (theo lịch đợt). */
    public static void requireSubmission(InnovationRound round, LocalDate today) {
        if (!canSubmit(round, today)) throw new AppException(ErrorCode.SUBMISSION_WINDOW_CLOSED);
    }

    /**
     * Hôm nay có nộp được theo lịch đợt không: đang trong giai đoạn Nộp mới nhất đã bắt đầu, hoặc
     * trong khoảng nộp trễ; không bao giờ nộp khi Chấm cấp Trường / Công bố đã bắt đầu hoặc đã qua
     * hạn chót.
     */
    public static boolean canSubmit(InnovationRound round, LocalDate today) {
        if (!isOpen(round, today) || !hasValidSchedule(round)) {
            return false;
        }
        var phases = round.getInnovationPhases();
        // Không bao giờ nộp khi Chấm cấp Trường hoặc Công bố đã bắt đầu.
        if (phases.stream()
                .anyMatch(
                        p ->
                                p.getStartDate() != null
                                        && !today.isBefore(day(p.getStartDate()))
                                        && (p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                                || (p.getPhaseType() == PhaseTypeEnum.SCORING
                                                        && p.getReviewCouncilLevel()
                                                                == ReviewCouncilLevelEnum.TRUONG))))
            return false;
        boolean pastDeadline =
                phases.stream()
                        .anyMatch(
                                p ->
                                        p.isDeadline()
                                                && p.getEndDate() != null
                                                && today.isAfter(effectiveDeadline(p)));
        // Giai đoạn Nộp mới nhất đã bắt đầu quyết định có được nộp
        // (trong hạn hoặc trong khoảng nộp trễ).
        var submission = currentSubmission(round, today);
        if (submission == null || pastDeadline) return false;
        if (!today.isAfter(day(submission.getEndDate()))) return true;
        if (!submission.isAllowLateSubmission()) return false;
        if (submission.getLateSubmissionUntil() != null)
            return !today.isAfter(day(submission.getLateSubmissionUntil()));
        // đợt cũ không có ngày trễ: được trễ tới khi giai đoạn khác bắt đầu (luật trước 2026-12-15)
        return phases.stream()
                .noneMatch(
                        p ->
                                p.getPhaseType() != null
                                        && p.getPhaseType() != PhaseTypeEnum.SUBMISSION
                                        && p.getStartDate() != null
                                        && !today.isBefore(day(p.getStartDate())));
    }

    /** Hạn chót cứng của giai đoạn: ngày "Nộp trễ đến" nếu bật nộp trễ, không thì ngày kết thúc. */
    public static LocalDate effectiveDeadline(InnovationPhase p) {
        return p.isAllowLateSubmission() && p.getLateSubmissionUntil() != null
                ? day(p.getLateSubmissionUntil())
                : day(p.getEndDate());
    }

    /** Giai đoạn Nộp đang áp dụng: giai đoạn Nộp bắt đầu gần nhất tính đến hôm nay. */
    private static InnovationPhase currentSubmission(InnovationRound round, LocalDate today) {
        return round.getInnovationPhases().stream()
                .filter(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.SUBMISSION
                                        && p.getStartDate() != null
                                        && p.getEndDate() != null)
                .filter(p -> !today.isBefore(day(p.getStartDate())))
                .max(Comparator.comparing(p -> day(p.getStartDate())))
                .orElse(null);
    }

    /**
     * Nộp hôm nay là nộp trễ. Lịch đợt: đã qua ngày kết thúc giai đoạn Nộp đang áp dụng. Lịch khoa:
     * khoa đã sang Chấm (nộp được là nhờ gia hạn, bài tự vào hội đồng đang chấm).
     */
    public static boolean isLateSubmission(
            InnovationRound round, String departmentId, LocalDate today) {
        if (round == null || round.getInnovationPhases() == null) return false;
        var own = round.scheduleOf(departmentId);
        // mở Nộp và chuyển Chấm trong cùng một ngày: hôm đó vẫn là trong hạn
        if (own != null)
            return own.getScoringStart() != null
                    && !today.isBefore(own.getScoringStart())
                    && (own.getSubmissionStart() == null
                            || own.getScoringStart().isAfter(own.getSubmissionStart()));
        var submission = currentSubmission(round, today);
        return submission != null && today.isAfter(day(submission.getEndDate()));
    }

    /**
     * Hôm nay hội đồng cấp {@code level} có chấm được theo lịch đợt không: đang trong giai đoạn
     * Chấm cùng cấp và Công bố chưa bắt đầu.
     */
    public static boolean canScore(
            InnovationRound round, ReviewCouncilLevelEnum level, LocalDate today) {
        if (!isOpen(round, today) || level == null || !hasValidSchedule(round)) return false;
        var phases = round.getInnovationPhases();
        if (phases.stream()
                .anyMatch(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                        && p.getStartDate() != null
                                        && !today.isBefore(day(p.getStartDate())))) return false;
        return phases.stream()
                .anyMatch(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.SCORING
                                        && p.getReviewCouncilLevel() == level
                                        && p.getStartDate() != null
                                        && p.getEndDate() != null
                                        && !today.isBefore(day(p.getStartDate()))
                                        && !today.isAfter(day(p.getEndDate())));
    }

    /** Chặn chấm khi ngoài giai đoạn Chấm theo lịch đợt. */
    public static void requireScoring(
            InnovationRound round, ReviewCouncilLevelEnum level, LocalDate today) {
        if (!canScore(round, level, today)) throw new AppException(ErrorCode.SCORING_WINDOW_CLOSED);
    }

    // ── Lịch con cấp khoa (2026-12-12) ───────────────────────────────────────

    /** Khung QLKH cho lịch khoa: từ đầu giai đoạn Nộp sớm nhất đến hết giai đoạn Chấm cấp Khoa. */
    public record Frame(LocalDate start, LocalDate end) {}

    /**
     * Khung cho lịch khoa: từ đầu giai đoạn Nộp sớm nhất đến hết Chấm cấp Khoa; null nếu đợt thiếu.
     */
    public static Frame facultyFrame(InnovationRound round) {
        if (round == null || round.getInnovationPhases() == null) return null;
        LocalDate start =
                round.getInnovationPhases().stream()
                        .filter(
                                p ->
                                        p.getPhaseType() == PhaseTypeEnum.SUBMISSION
                                                && p.getStartDate() != null)
                        .map(p -> day(p.getStartDate()))
                        .min(Comparator.naturalOrder())
                        .orElse(null);
        LocalDate end =
                round.getInnovationPhases().stream()
                        .filter(
                                p ->
                                        p.getPhaseType() == PhaseTypeEnum.SCORING
                                                && p.getReviewCouncilLevel()
                                                        == ReviewCouncilLevelEnum.KHOA
                                                && p.getEndDate() != null)
                        .map(p -> day(p.getEndDate()))
                        .max(Comparator.naturalOrder())
                        .orElse(null);
        return start == null || end == null ? null : new Frame(start, end);
    }

    /**
     * Lịch khoa hợp lệ: Nộp bắt đầu trước Chấm, Nộp kết thúc không sau Chấm (được chồng khi gia hạn
     * nộp trễ), cả hai trong khung QLKH.
     */
    public static void validateFacultyWindow(
            InnovationRound round,
            LocalDate submissionStart,
            LocalDate submissionEnd,
            LocalDate scoringStart,
            LocalDate scoringEnd) {
        if (submissionStart == null
                || submissionEnd == null
                || scoringStart == null
                || scoringEnd == null)
            throw new AppException(
                    ErrorCode.PHASE_DATES_INVALID, "Nhập đủ ngày Nộp và Chấm của khoa.");
        if (submissionStart.isAfter(submissionEnd) || scoringStart.isAfter(scoringEnd))
            throw new AppException(
                    ErrorCode.PHASE_DATES_INVALID, "Ngày bắt đầu phải trước ngày kết thúc.");
        if (scoringStart.isBefore(submissionStart) || submissionEnd.isAfter(scoringEnd))
            throw new AppException(
                    ErrorCode.PHASE_DATES_INVALID,
                    "Giai đoạn Chấm phải bắt đầu sau khi mở Nộp, và hạn Nộp không được sau hạn Chấm.");
        Frame frame = facultyFrame(round);
        if (frame == null) throw new AppException(ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND);
        if (submissionStart.isBefore(frame.start()) || scoringEnd.isAfter(frame.end()))
            throw new AppException(
                    ErrorCode.PHASE_DATES_INVALID,
                    "Lịch khoa phải nằm trong khung của đợt ("
                            + frame.start()
                            + " → "
                            + frame.end()
                            + "). Cần dài hơn: đề nghị Phòng QLKH gia hạn giai đoạn Chấm cấp Khoa của đợt.");
    }

    /**
     * Có thể nộp sáng kiến của khoa {@code departmentId}: theo lịch khoa nếu có, không thì theo
     * lịch đợt.
     */
    public static boolean canSubmit(InnovationRound round, String departmentId, LocalDate today) {
        var own = round == null ? null : round.scheduleOf(departmentId);
        if (own == null) return canSubmit(round, today);
        if (!isOpen(round, today) || !hasValidSchedule(round)) return false;
        Frame frame = facultyFrame(round);
        return own.submissionOpen(today) && frame != null && !today.isAfter(frame.end());
    }

    /**
     * Còn trong hạn nộp (không tính nộp trễ): tác giả vẫn được sửa bài đã nộp. Lịch khoa: trong
     * khoảng Nộp của khoa; lịch đợt: giai đoạn Nộp đang áp dụng chưa qua ngày kết thúc.
     */
    public static boolean beforeSubmissionDeadline(
            InnovationRound round, String departmentId, LocalDate today) {
        if (!canSubmit(round, departmentId, today)) return false;
        if (round.scheduleOf(departmentId) != null) return true;
        return round.getInnovationPhases().stream()
                .filter(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.SUBMISSION
                                        && p.getStartDate() != null
                                        && p.getEndDate() != null)
                .filter(p -> !today.isBefore(day(p.getStartDate())))
                .max(Comparator.comparing(p -> day(p.getStartDate())))
                .map(p -> !today.isAfter(day(p.getEndDate())))
                .orElse(false);
    }

    /** Chặn nộp khi khoa {@code departmentId} không nộp được hôm nay (xét lịch khoa). */
    public static void requireSubmission(
            InnovationRound round, String departmentId, LocalDate today) {
        if (!canSubmit(round, departmentId, today))
            throw new AppException(ErrorCode.SUBMISSION_WINDOW_CLOSED);
    }

    /**
     * Cấp Khoa có lịch riêng: chấm theo cửa sổ Chấm của khoa; cấp Trường / khoa không có lịch: theo
     * đợt.
     */
    public static boolean canScore(
            InnovationRound round,
            ReviewCouncilLevelEnum level,
            String departmentId,
            LocalDate today) {
        var own =
                level == ReviewCouncilLevelEnum.KHOA && round != null
                        ? round.scheduleOf(departmentId)
                        : null;
        if (own == null) return canScore(round, level, today);
        if (!isOpen(round, today) || !hasValidSchedule(round)) return false;
        if (round.getInnovationPhases().stream()
                .anyMatch(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                        && p.getStartDate() != null
                                        && !today.isBefore(day(p.getStartDate())))) return false;
        return own.scoringOpen(today);
    }

    /** Chặn chấm khi ngoài giai đoạn Chấm (có xét lịch riêng của khoa). */
    public static void requireScoring(
            InnovationRound round,
            ReviewCouncilLevelEnum level,
            String departmentId,
            LocalDate today) {
        if (!canScore(round, level, departmentId, today))
            throw new AppException(ErrorCode.SCORING_WINDOW_CLOSED);
    }

    /** Hôm nay đang trong giai đoạn Công bố của đợt. */
    public static boolean canPublish(InnovationRound round, LocalDate today) {
        if (!isOpen(round, today) || !hasValidSchedule(round)) return false;
        return round.getInnovationPhases().stream()
                .anyMatch(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                        && !today.isBefore(day(p.getStartDate()))
                                        && !today.isAfter(day(p.getEndDate())));
    }

    /** Chặn thao tác công bố khi ngoài giai đoạn Công bố. */
    public static void requirePublication(InnovationRound round, LocalDate today) {
        if (!canPublish(round, today)) throw new AppException(ErrorCode.PUBLICATION_WINDOW_CLOSED);
    }
}
