package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lịch của các đợt đang hoạt động nhìn từ người đăng nhập (trang chủ, mục 10): giai đoạn Nộp / Chấm
 * cấp Khoa lấy theo lịch riêng của khoa người dùng nếu khoa đã đặt.
 */
@Service
@RequiredArgsConstructor
public class MyScheduleService {
    private final InnovationRoundRepository rounds;
    private final UserRepository users;

    /**
     * Một giai đoạn trên lịch: {@code faculty} = lấy theo lịch riêng của khoa; {@code current} /
     * {@code done} so với hôm nay.
     */
    public record Phase(
            String name,
            String type,
            String level,
            LocalDate start,
            LocalDate end,
            boolean deadline,
            boolean current,
            boolean done,
            boolean faculty) {}

    /** Hạn gần nhất sắp tới và số ngày còn lại. */
    public record Deadline(String label, LocalDate date, long daysLeft) {}

    /** Lịch của một đợt đang hoạt động nhìn từ người dùng. */
    public record RoundSchedule(
            String roundId,
            String roundName,
            String departmentName,
            boolean facultySchedule,
            LocalDate today,
            List<Phase> phases,
            Deadline nextDeadline,
            boolean submissionOpen) {}

    /** Lịch các đợt đang hoạt động của người đang đăng nhập. */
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
