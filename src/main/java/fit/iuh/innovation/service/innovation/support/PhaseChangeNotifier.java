package fit.iuh.innovation.service.innovation.support;

import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.notification.entity.Notification;
import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Báo cho người liên quan khi thời gian giai đoạn thay đổi (mục 10). Gọi ở controller: chụp lịch
 * trước khi sửa ({@link #snapshot}), sửa xong gọi {@link #notifyIfChanged}. Đợt (ACTIVE) đổi lịch:
 * báo giảng viên, QTV khoa, thư ký. Lịch riêng của khoa đổi: báo người trong khoa. Lịch khoa nằm
 * ngoài khung mới của đợt: báo QTV khoa đó để chỉnh lại (không tự cắt ngày).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PhaseChangeNotifier {
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final InnovationRoundRepository rounds;
    private final UserRepository users;
    private final NotificationService notifications;

    /**
     * Lịch của đợt tại một thời điểm: giai đoạn (khoá → "tên|bắt đầu|kết thúc") và lịch riêng từng
     * khoa.
     */
    public record Snapshot(
            String roundId, Map<String, PhaseDates> phases, Map<String, DeptDates> departments) {
        static Snapshot empty(String roundId) {
            return new Snapshot(roundId, Map.of(), Map.of());
        }
    }

    /** Ngày của một giai đoạn. */
    public record PhaseDates(String name, LocalDate start, LocalDate end) {}

    /** Lịch riêng của một khoa. */
    public record DeptDates(
            String name,
            LocalDate submissionStart,
            LocalDate submissionEnd,
            LocalDate scoringStart,
            LocalDate scoringEnd) {}

    /** Chụp lịch hiện tại của đợt (gọi trước khi sửa). */
    @Transactional(readOnly = true)
    public Snapshot snapshot(String roundId) {
        if (roundId == null) return Snapshot.empty(null);
        try {
            return rounds.findById(roundId)
                    .map(PhaseChangeNotifier::capture)
                    .orElse(Snapshot.empty(roundId));
        } catch (RuntimeException e) { // không để việc chụp lịch làm hỏng thao tác chính
            log.warn("Không chụp được lịch đợt {}: {}", roundId, e.getMessage());
            return Snapshot.empty(roundId);
        }
    }

    /** So lịch hiện tại với {@code before}; có thay đổi thì gửi thông báo. Lỗi gửi chỉ ghi log. */
    @Transactional(readOnly = true)
    public void notifyIfChanged(Snapshot before) {
        if (before == null || before.roundId() == null) return;
        try {
            rounds.findById(before.roundId()).ifPresent(round -> send(before, round));
        } catch (RuntimeException e) {
            log.warn(
                    "Không gửi được thông báo đổi lịch đợt {}: {}",
                    before.roundId(),
                    e.getMessage());
        }
    }

    static Snapshot capture(InnovationRound round) {
        Map<String, PhaseDates> phases = new LinkedHashMap<>();
        if (round.getInnovationPhases() != null)
            round.getInnovationPhases().stream()
                    .sorted(
                            Comparator.comparing(
                                    InnovationPhase::getPhaseOrder,
                                    Comparator.nullsLast(Integer::compareTo)))
                    .forEach(
                            p ->
                                    phases.put(
                                            key(p),
                                            new PhaseDates(
                                                    p.getName(),
                                                    day(p.getStartDate()),
                                                    day(p.getEndDate()))));
        Map<String, DeptDates> depts = new TreeMap<>();
        if (round.getDepartmentSchedules() != null)
            for (DepartmentRoundSchedule s : round.getDepartmentSchedules())
                if (s.departmentId() != null)
                    depts.put(
                            s.departmentId(),
                            new DeptDates(
                                    s.getDepartment().getDepartmentName(),
                                    s.getSubmissionStart(),
                                    s.getSubmissionEnd(),
                                    s.getScoringStart(),
                                    s.getScoringEnd()));
        return new Snapshot(round.getId(), phases, depts);
    }

    private static String key(InnovationPhase p) {
        return p.getPhaseType()
                + ":"
                + p.getReviewCouncilLevel()
                + ":"
                + (p.getId() == null ? p.getPhaseOrder() : p.getId());
    }

    private static LocalDate day(Date d) {
        return d == null ? null : InnovationSchedule.day(d);
    }

    private void send(Snapshot before, InnovationRound round) {
        Snapshot after = capture(round);
        boolean active = round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE;
        if (!active) return; // đợt nháp / đã kết thúc: chưa ai cần biết
        List<NotificationService.Message> messages = new ArrayList<>();
        String stamp =
                String.valueOf(
                        System.currentTimeMillis()
                                / 60_000); // bấm lưu 2 lần trong một phút chỉ báo một lần

        // ── giai đoạn của đợt ───────────────────────────────────────────
        List<String> phaseLines = phaseChanges(before.phases(), after.phases());
        if (!phaseLines.isEmpty()) {
            String content = String.join("\n", phaseLines);
            String hash = Integer.toHexString((before.phases() + "→" + after.phases()).hashCode());
            for (User u : roundAudience())
                messages.add(
                        new NotificationService.Message(
                                u.getId(),
                                "Đợt “" + round.getName() + "” đổi thời gian giai đoạn",
                                content,
                                Notification.Type.PHASE_SCHEDULE_CHANGED,
                                "/dashboard",
                                "phase:"
                                        + round.getId()
                                        + ":"
                                        + hash
                                        + ":"
                                        + stamp
                                        + ":"
                                        + u.getId()));
            // lịch khoa vượt khung mới
            var frame = InnovationSchedule.facultyFrame(round);
            if (frame != null)
                after.departments()
                        .forEach(
                                (deptId, d) -> {
                                    boolean outside =
                                            (d.submissionStart() != null
                                                            && d.submissionStart()
                                                                    .isBefore(frame.start()))
                                                    || (d.scoringEnd() != null
                                                            && d.scoringEnd().isAfter(frame.end()));
                                    if (!outside) return;
                                    for (User u :
                                            users.findAllByDepartment_IdAndRoles_Name(
                                                    deptId, PredefinedRole.QUAN_TRI_VIEN_KHOA))
                                        messages.add(
                                                new NotificationService.Message(
                                                        u.getId(),
                                                        "Lịch khoa vượt khung mới của đợt",
                                                        "Khung Trường giao mới: "
                                                                + fmt(frame.start())
                                                                + " – "
                                                                + fmt(frame.end())
                                                                + ". Lịch của "
                                                                + d.name()
                                                                + " đang nằm ngoài khung, cần chỉnh lại ở trang Giai đoạn khoa.",
                                                        Notification.Type.PHASE_SCHEDULE_CHANGED,
                                                        "/faculty/schedule?roundId="
                                                                + round.getId(),
                                                        "phase-frame:"
                                                                + round.getId()
                                                                + ":"
                                                                + deptId
                                                                + ":"
                                                                + hash
                                                                + ":"
                                                                + stamp
                                                                + ":"
                                                                + u.getId()));
                                });
        }

        // ── lịch riêng của từng khoa ────────────────────────────────────
        Set<String> deptIds = new TreeSet<>(before.departments().keySet());
        deptIds.addAll(after.departments().keySet());
        for (String deptId : deptIds) {
            DeptDates was = before.departments().get(deptId), now = after.departments().get(deptId);
            if (Objects.equals(was, now)) continue;
            String content = deptContent(was, now, round);
            String hash = Integer.toHexString((was + "→" + now).hashCode());
            for (User u : users.findByDepartment_Id(deptId)) {
                if (u.isDisabled()) continue;
                messages.add(
                        new NotificationService.Message(
                                u.getId(),
                                "Khoa đổi thời gian giai đoạn của đợt “" + round.getName() + "”",
                                content,
                                Notification.Type.PHASE_SCHEDULE_CHANGED,
                                "/dashboard",
                                "phase-dept:"
                                        + round.getId()
                                        + ":"
                                        + deptId
                                        + ":"
                                        + hash
                                        + ":"
                                        + stamp
                                        + ":"
                                        + u.getId()));
            }
        }
        if (!messages.isEmpty()) notifications.send(messages);
    }

    /** Một dòng cho mỗi giai đoạn thêm / bớt / đổi ngày. */
    static List<String> phaseChanges(
            Map<String, PhaseDates> before, Map<String, PhaseDates> after) {
        List<String> lines = new ArrayList<>();
        after.forEach(
                (k, now) -> {
                    PhaseDates was = before.get(k);
                    if (was == null)
                        lines.add(now.name() + ": " + range(now.start(), now.end()) + " (mới)");
                    else if (!Objects.equals(was.start(), now.start())
                            || !Objects.equals(was.end(), now.end()))
                        lines.add(
                                now.name()
                                        + ": "
                                        + range(now.start(), now.end())
                                        + " (trước "
                                        + range(was.start(), was.end())
                                        + ")");
                });
        before.forEach(
                (k, was) -> {
                    if (!after.containsKey(k)) lines.add(was.name() + ": đã bỏ");
                });
        return lines;
    }

    private static String deptContent(DeptDates was, DeptDates now, InnovationRound round) {
        if (now == null) return "Khoa bỏ lịch riêng, quay về theo lịch của đợt.";
        StringBuilder sb = new StringBuilder();
        if (was == null) sb.append("Khoa đặt lịch riêng (trước đây theo lịch đợt).\n");
        sb.append("Nộp sáng kiến: ").append(range(now.submissionStart(), now.submissionEnd()));
        if (was != null
                && !(Objects.equals(was.submissionStart(), now.submissionStart())
                        && Objects.equals(was.submissionEnd(), now.submissionEnd())))
            sb.append(" (trước ")
                    .append(range(was.submissionStart(), was.submissionEnd()))
                    .append(")");
        sb.append("\nChấm cấp Khoa: ").append(range(now.scoringStart(), now.scoringEnd()));
        if (was != null
                && !(Objects.equals(was.scoringStart(), now.scoringStart())
                        && Objects.equals(was.scoringEnd(), now.scoringEnd())))
            sb.append(" (trước ").append(range(was.scoringStart(), was.scoringEnd())).append(")");
        return sb.toString();
    }

    private List<User> roundAudience() {
        Set<String> roles =
                Set.of(
                        PredefinedRole.GIANG_VIEN,
                        PredefinedRole.QUAN_TRI_VIEN_KHOA,
                        PredefinedRole.THU_KY);
        return users.findActiveWithRoles().stream()
                .filter(
                        u ->
                                u.getRoles() != null
                                        && u.getRoles().stream()
                                                .anyMatch(r -> roles.contains(r.getName())))
                .toList();
    }

    private static String range(LocalDate a, LocalDate b) {
        return fmt(a) + " – " + fmt(b);
    }

    private static String fmt(LocalDate d) {
        return d == null ? "?" : d.format(DMY);
    }
}
