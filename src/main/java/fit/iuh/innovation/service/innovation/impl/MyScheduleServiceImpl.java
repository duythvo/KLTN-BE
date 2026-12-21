package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.MyScheduleService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link MyScheduleService}. */
@Service
@RequiredArgsConstructor
public class MyScheduleServiceImpl implements MyScheduleService {
    private final InnovationRoundRepository rounds;
    private final UserRepository users;

    @Override
    @Transactional(readOnly = true)
    public List<RoundSchedule> mine() {
        User me =
                users.findByPersonalId(
                                SecurityContextHolder.getContext().getAuthentication().getName())
                        .orElse(null);
        String deptId =
                me == null || me.getDepartment() == null ? null : me.getDepartment().getId();
        String deptName =
                me == null || me.getDepartment() == null
                        ? null
                        : me.getDepartment().getDepartmentName();
        LocalDate today = InnovationSchedule.today();
        return rounds.findAll().stream()
                .filter(r -> r.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE)
                .sorted(
                        Comparator.comparing(
                                InnovationRound::getName, Comparator.nullsLast(String::compareTo)))
                .map(r -> build(r, deptId, deptName, today))
                .toList();
    }

    static RoundSchedule build(
            InnovationRound round, String deptId, String deptName, LocalDate today) {
        DepartmentRoundSchedule own = round.scheduleOf(deptId);
        List<InnovationPhase> sorted =
                round.getInnovationPhases() == null
                        ? List.of()
                        : round.getInnovationPhases().stream()
                                .sorted(
                                        Comparator.comparing(
                                                        (InnovationPhase p) ->
                                                                InnovationSchedule.day(
                                                                        p.getStartDate()),
                                                        Comparator.nullsLast(
                                                                Comparator.naturalOrder()))
                                                .thenComparing(
                                                        InnovationPhase::getPhaseOrder,
                                                        Comparator.nullsLast(Integer::compareTo)))
                                .toList();
        List<Phase> phases = new ArrayList<>();
        boolean submissionDone = false, scoringDone = false;
        for (InnovationPhase p : sorted) {
            LocalDate start =
                    p.getStartDate() == null ? null : InnovationSchedule.day(p.getStartDate());
            LocalDate end = p.getEndDate() == null ? null : InnovationSchedule.day(p.getEndDate());
            boolean faculty = false;
            if (own != null && p.getPhaseType() == PhaseTypeEnum.SUBMISSION) {
                if (submissionDone) continue; // lịch khoa chỉ có một khoảng Nộp
                start = own.getSubmissionStart();
                end = own.getSubmissionEnd();
                faculty = true;
                submissionDone = true;
            } else if (own != null
                    && p.getPhaseType() == PhaseTypeEnum.SCORING
                    && p.getReviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA) {
                if (scoringDone) continue;
                start = own.getScoringStart();
                end = own.getScoringEnd();
                faculty = true;
                scoringDone = true;
            }
            boolean current =
                    start != null && end != null && !today.isBefore(start) && !today.isAfter(end);
            boolean done = end != null && today.isAfter(end);
            phases.add(
                    new Phase(
                            p.getName(),
                            p.getPhaseType() == null ? null : p.getPhaseType().name(),
                            p.getReviewCouncilLevel() == null
                                    ? null
                                    : p.getReviewCouncilLevel().name(),
                            start,
                            end,
                            p.isDeadline(),
                            current,
                            done,
                            faculty));
        }
        // hạn gần nhất: kết thúc của giai đoạn đang diễn ra,
        // chưa có thì ngày bắt đầu của giai đoạn kế tiếp
        Deadline next =
                phases.stream()
                        .filter(Phase::current)
                        .min(Comparator.comparing(Phase::end))
                        .map(
                                p ->
                                        new Deadline(
                                                "Hạn " + p.name(),
                                                p.end(),
                                                ChronoUnit.DAYS.between(today, p.end())))
                        .or(
                                () ->
                                        phases.stream()
                                                .filter(
                                                        p ->
                                                                p.start() != null
                                                                        && p.start().isAfter(today))
                                                .min(Comparator.comparing(Phase::start))
                                                .map(
                                                        p ->
                                                                new Deadline(
                                                                        "Bắt đầu " + p.name(),
                                                                        p.start(),
                                                                        ChronoUnit.DAYS.between(
                                                                                today, p.start()))))
                        .orElse(null);
        return new RoundSchedule(
                round.getId(),
                round.getName(),
                deptName,
                own != null,
                today,
                phases,
                next,
                InnovationSchedule.canSubmit(round, deptId, today));
    }
}
