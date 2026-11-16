package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.EnumSet;

/** API dates represent calendar days, serialized as UTC dates, with inclusive end days. */
public final class InnovationSchedule {
    private InnovationSchedule() {}

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    public static LocalDate day(Date date) {
        return java.time.Instant.ofEpochMilli(date.getTime()).atZone(ZoneOffset.UTC).toLocalDate();
    }

    public static void validate(Date start, Date end, List<InnovationPhaseRequest> phases) {
        if (start == null || end == null || !day(end).isAfter(day(start))) {
            throw new AppException(ErrorCode.ROUND_DATES_INVALID);
        }
        if (phases == null || phases.isEmpty()) throw new AppException(ErrorCode.ROUND_PHASES_REQUIRED);
        LocalDate previousEnd = null;
        int previousStage = -1;
        int deadlines = 0;
        for (int i = 0; i < phases.size(); i++) {
            var phase = phases.get(i);
            if (phase == null || phase.name() == null || phase.name().isBlank()
                    || phase.phaseTypeEnum() == null || phase.phaseOrer() == null || phase.phaseOrer() != i + 1
                    || (phase.phaseTypeEnum() == PhaseTypeEnum.SCORING && phase.reviewCouncilLevel() == null)) {
                throw new AppException(ErrorCode.PHASE_DETAILS_INVALID);
            }
            if (phase.startDate() == null || phase.endDate() == null
                    || day(phase.startDate()).isAfter(day(phase.endDate()))
                    || day(phase.startDate()).isBefore(day(start)) || day(phase.endDate()).isAfter(day(end))) {
                throw new AppException(ErrorCode.PHASE_DATES_INVALID);
            }
            if (previousEnd != null && !day(phase.startDate()).isAfter(previousEnd)) {
                throw new AppException(ErrorCode.PHASE_DATES_OVERLAP);
            }
            int stage = switch (phase.phaseTypeEnum()) {
                case SUBMISSION -> 0;
                case SCORING -> phase.reviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA ? 1 : 2;
                case ANNOUNCEMENT -> 3;
            };
            if (stage < previousStage) throw new AppException(ErrorCode.PHASE_SEQUENCE_INVALID);
            previousStage = stage;
            if (phase.isDeadline()) deadlines++;
            if (deadlines > 1 || (phase.isDeadline() && phase.allowLateSubmission())
                    || ((phase.isDeadline() || phase.allowLateSubmission()) && phase.phaseTypeEnum() != PhaseTypeEnum.SUBMISSION)) {
                throw new AppException(ErrorCode.PHASE_DEADLINE_INVALID);
            }
            previousEnd = day(phase.endDate());
        }
        var types = EnumSet.noneOf(PhaseTypeEnum.class);
        phases.forEach(p -> types.add(p.phaseTypeEnum()));
        if (!types.containsAll(EnumSet.allOf(PhaseTypeEnum.class))) throw new AppException(ErrorCode.ROUND_PHASES_REQUIRED);
    }

    public static boolean hasValidSchedule(InnovationRound round) {
        if (round == null || round.getInnovationPhases() == null) return false;
        var phases = round.getInnovationPhases().stream()
                .sorted(Comparator.comparing(InnovationPhase::getPhaseOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(p -> new InnovationPhaseRequest(p.getName(), p.getPhaseType(), p.getStartDate(), p.getEndDate(),
                        p.getDescription(), p.getReviewCouncilLevel(), p.getPhaseOrder(), p.isDeadline(), p.isAllowLateSubmission()))
                .toList();
        try {
            validate(round.getStartDate(), round.getEndDate(), phases);
            return true;
        } catch (AppException invalidSchedule) {
            return false;
        }
    }

    public static boolean shouldActivateToday(InnovationRound round, LocalDate today) {
        return round != null && round.getInnovationRoundStatus() == InnovationRoundStatus.DRAFT
                && round.getStartDate() != null && day(round.getStartDate()).equals(today)
                && hasValidSchedule(round);
    }

    public static boolean isOpen(InnovationRound round, LocalDate today) {
        return round != null && round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE
                && round.getStartDate() != null && round.getEndDate() != null
                && !today.isBefore(day(round.getStartDate())) && !today.isAfter(day(round.getEndDate()));
    }

    public static void requireSubmission(InnovationRound round, LocalDate today) {
        if (!canSubmit(round, today)) throw new AppException(ErrorCode.SUBMISSION_WINDOW_CLOSED);
    }

    public static boolean canSubmit(InnovationRound round, LocalDate today) {
        if (!isOpen(round, today) || !hasValidSchedule(round)) {
            return false;
        }
        var phases = round.getInnovationPhases();
        // Late submission must never carry over into scoring or publication, including legacy schedules.
        if (phases.stream().anyMatch(p -> p.getPhaseType() != null && p.getPhaseType() != PhaseTypeEnum.SUBMISSION
                && p.getStartDate() != null && !today.isBefore(day(p.getStartDate())))) return false;
        boolean pastDeadline = phases.stream().anyMatch(p -> p.isDeadline() && p.getEndDate() != null
                && today.isAfter(day(p.getEndDate())));
        // The latest submission phase that has started governs late submission between phases.
        var submission = phases.stream()
                .filter(p -> p.getPhaseType() == PhaseTypeEnum.SUBMISSION && p.getStartDate() != null && p.getEndDate() != null)
                .filter(p -> !today.isBefore(day(p.getStartDate())))
                .max(Comparator.comparing(p -> day(p.getStartDate())));
        boolean allowed = submission.map(p -> !today.isAfter(day(p.getEndDate())) || p.isAllowLateSubmission()).orElse(false);
        return !pastDeadline && allowed;
    }

    public static boolean canScore(InnovationRound round, ReviewCouncilLevelEnum level, LocalDate today) {
        if (!isOpen(round, today) || level == null || !hasValidSchedule(round)) return false;
        var phases = round.getInnovationPhases();
        if (phases.stream().anyMatch(p -> p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT && p.getStartDate() != null
                && !today.isBefore(day(p.getStartDate())))) return false;
        return phases.stream().anyMatch(p -> p.getPhaseType() == PhaseTypeEnum.SCORING
                && p.getReviewCouncilLevel() == level && p.getStartDate() != null && p.getEndDate() != null
                && !today.isBefore(day(p.getStartDate())) && !today.isAfter(day(p.getEndDate())));
    }

    public static void requireScoring(InnovationRound round, ReviewCouncilLevelEnum level, LocalDate today) {
        if (!canScore(round, level, today)) throw new AppException(ErrorCode.SCORING_WINDOW_CLOSED);
    }

    public static boolean canPublish(InnovationRound round, LocalDate today) {
        if (!isOpen(round, today) || !hasValidSchedule(round)) return false;
        return round.getInnovationPhases().stream().anyMatch(p -> p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                && !today.isBefore(day(p.getStartDate())) && !today.isAfter(day(p.getEndDate())));
    }

    public static void requirePublication(InnovationRound round, LocalDate today) {
        if (!canPublish(round, today)) throw new AppException(ErrorCode.PUBLICATION_WINDOW_CLOSED);
    }
}
