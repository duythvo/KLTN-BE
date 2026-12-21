package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.innovation.DepartmentRoundScheduleRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.council.CouncilSchedule;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lịch con cấp khoa trong một đợt: Nộp ở khoa → Chấm ở khoa. Khoa tự đặt trong khung QLKH, tự
 * chuyển giai đoạn, gia hạn (nộp trễ vẫn nộp được; bài trễ tự vào hội đồng khoa đang chấm) và kết
 * thúc chấm để chuyển bài đạt lên Trường.
 */
@Service
@RequiredArgsConstructor
public class DepartmentScheduleService {
    private final InnovationRoundRepository rounds;
    private final DepartmentRoundScheduleRepository schedules;
    private final DepartmentRepository departments;
    private final CouncilRepository councils;
    private final UserRepository users;

    @org.springframework.beans.factory.annotation.Autowired @Lazy
    private fit.iuh.innovation.service.council.CouncilService councilService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private UnassignedInnovationGuard unassignedGuard;

    /** Giai đoạn hiện tại của khoa trong đợt (tính theo lịch khoa và hôm nay). */
    public enum Stage {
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
    public record View(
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
    public record Request(
            LocalDate submissionStart,
            LocalDate submissionEnd,
            LocalDate scoringStart,
            LocalDate scoringEnd) {}

    /** Gia hạn: ngày kết thúc Nộp / Chấm mới (không gửi thì giữ nguyên). */
    public record ExtendRequest(LocalDate submissionEnd, LocalDate scoringEnd) {}

    /** Kết quả kết thúc Chấm: lịch mới và số sáng kiến đã chốt. */
    public record FinishResult(View schedule, int settled) {}

    // ── đọc ──────────────────────────────────────────────────────────────────

    /**
     * Lịch của các khoa trong đợt: Admin / QLKH thấy mọi khoa, quản trị khoa chỉ thấy khoa mình.
     */
    @Transactional(readOnly = true)
    public List<View> list(String roundId) {
        InnovationRound round = round(roundId);
        User actor = actor();
        List<Department> scope =
                global(actor)
                        ? departments.findAll()
                        : actor.getDepartment() == null
                                ? List.of()
                                : List.of(actor.getDepartment());
        return scope.stream()
                .sorted(Comparator.comparing(d -> Objects.toString(d.getDepartmentName(), "")))
                .map(d -> view(round, d))
                .toList();
    }

    /** Lịch của một khoa (chỉ khoa mình nếu không phải Admin / QLKH). */
    @Transactional(readOnly = true)
    public View get(String roundId, String departmentId) {
        InnovationRound round = round(roundId);
        return view(round, department(departmentId));
    }

    // ── ghi ──────────────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round", "councils"},
            allEntries = true)
    /** Đặt / sửa lịch riêng của khoa (đợt phải đang hoạt động, lịch nằm trong khung QLKH). */
    public View save(String roundId, String departmentId, Request request) {
        InnovationRound round = editableRound(roundId);
        Department dept = department(departmentId);
        InnovationSchedule.validateFacultyWindow(
                round,
                request.submissionStart(),
                request.submissionEnd(),
                request.scoringStart(),
                request.scoringEnd());
        DepartmentRoundSchedule s = round.scheduleOf(departmentId);
        if (s == null) {
            s = DepartmentRoundSchedule.builder().innovationRound(round).department(dept).build();
            round.getDepartmentSchedules().add(s);
        }
        apply(
                s,
                request.submissionStart(),
                request.submissionEnd(),
                request.scoringStart(),
                request.scoringEnd());
        return persist(round, s);
    }

    /** Chuyển sang Chấm điểm ngay hôm nay: đóng Nộp (từ hôm qua), mở Chấm từ hôm nay. */
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round", "councils"},
            allEntries = true)
    public View advance(String roundId, String departmentId) {
        InnovationRound round = editableRound(roundId);
        DepartmentRoundSchedule s = ensure(round, departmentId);
        LocalDate today = InnovationSchedule.today();
        if (!today.isBefore(s.getScoringStart()) && today.isAfter(s.getSubmissionEnd()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Khoa đã ở giai đoạn Chấm điểm.");
        LocalDate subEnd = today.minusDays(1);
        if (subEnd.isBefore(s.getSubmissionStart()))
            subEnd = today; // mở Nộp hôm nay: hết hôm nay mới đóng
        if (subEnd.isAfter(s.getSubmissionEnd())) subEnd = s.getSubmissionEnd();
        LocalDate scoreEnd = s.getScoringEnd().isBefore(today) ? today : s.getScoringEnd();
        InnovationSchedule.validateFacultyWindow(
                round, s.getSubmissionStart(), subEnd, today, scoreEnd);
        apply(s, s.getSubmissionStart(), subEnd, today, scoreEnd);
        return persist(round, s);
    }

    /**
     * Gia hạn: chỉ lùi hạn Nộp / hạn Chấm (nộp trễ khi đang chấm thì bài tự vào hội đồng khoa đang
     * mở).
     */
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round", "councils"},
            allEntries = true)
    public View extend(String roundId, String departmentId, ExtendRequest request) {
        InnovationRound round = editableRound(roundId);
        DepartmentRoundSchedule s = ensure(round, departmentId);
        LocalDate subEnd =
                request.submissionEnd() == null ? s.getSubmissionEnd() : request.submissionEnd();
        LocalDate scoreEnd =
                request.scoringEnd() == null ? s.getScoringEnd() : request.scoringEnd();
        if (subEnd.isBefore(s.getSubmissionEnd()) || scoreEnd.isBefore(s.getScoringEnd()))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Gia hạn chỉ được lùi ngày kết thúc, không rút ngắn.");
        if (subEnd.isBefore(InnovationSchedule.today())
                && request.submissionEnd() != null
                && !subEnd.equals(s.getSubmissionEnd()))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST, "Hạn nộp mới phải từ hôm nay trở đi.");
        if (subEnd.isAfter(scoreEnd)) scoreEnd = subEnd; // nộp trễ phải còn được chấm
        InnovationSchedule.validateFacultyWindow(
                round, s.getSubmissionStart(), subEnd, s.getScoringStart(), scoreEnd);
        apply(s, s.getSubmissionStart(), subEnd, s.getScoringStart(), scoreEnd);
        return persist(round, s);
    }

    /**
     * Kết thúc Chấm của khoa hôm nay: chốt kết quả theo phiếu đã có, bài đạt chuyển lên cấp Trường.
     */
    @Transactional
    @CacheEvict(
            value = {
                "innovations",
                "innovation",
                "innovation-rounds",
                "innovation-round",
                "councils"
            },
            allEntries = true)
    public FinishResult finishScoring(String roundId, String departmentId) {
        InnovationRound round = editableRound(roundId);
        DepartmentRoundSchedule s = ensure(round, departmentId);
        if (unassignedGuard != null) unassignedGuard.requireNone(roundId, departmentId);
        LocalDate today = InnovationSchedule.today();
        // đóng cả Nộp lẫn Chấm từ hôm qua (giai đoạn đã sang "Đã kết thúc");
        // mở trong hôm nay thì lùi cả khoảng về hôm qua
        LocalDate end = today.minusDays(1);
        LocalDate start = s.getScoringStart().isAfter(end) ? end : s.getScoringStart();
        LocalDate subStart = s.getSubmissionStart().isAfter(start) ? start : s.getSubmissionStart();
        LocalDate subEnd = s.getSubmissionEnd().isAfter(end) ? end : s.getSubmissionEnd();
        if (subEnd.isBefore(subStart)) subEnd = subStart;
        var frame = InnovationSchedule.facultyFrame(round);
        if (frame != null
                && subStart.isBefore(
                        frame.start())) { // mở nộp ngay ngày đầu khung: giữ trong khung, kết
            // thúc hôm nay
            end = today;
            start = s.getScoringStart().isAfter(today) ? today : s.getScoringStart();
            subStart = s.getSubmissionStart();
            subEnd = s.getSubmissionEnd().isAfter(today) ? today : s.getSubmissionEnd();
        }
        apply(s, subStart, subEnd, start, end);
        persist(round, s);
        int settled = councilService.concludeFacultyCouncils(roundId, departmentId);
        return new FinishResult(view(round, s.getDepartment()), settled);
    }

    /** Bỏ lịch riêng: khoa quay về theo lịch đợt. */
    @Transactional
    @CacheEvict(
            value = {"innovation-rounds", "innovation-round", "councils"},
            allEntries = true)
    public View reset(String roundId, String departmentId) {
        InnovationRound round = editableRound(roundId);
        Department dept = department(departmentId);
        DepartmentRoundSchedule s = round.scheduleOf(departmentId);
        if (s != null) {
            round.getDepartmentSchedules().remove(s);
            schedules.delete(s);
            schedules.flush();
        }
        return view(round, dept);
    }

    // ── nội bộ ───────────────────────────────────────────────────────────────

    /** Lịch riêng của khoa; chưa có thì tạo từ lịch đợt làm điểm xuất phát. */
    private DepartmentRoundSchedule ensure(InnovationRound round, String departmentId) {
        DepartmentRoundSchedule s = round.scheduleOf(departmentId);
        if (s != null) return s;
        // chưa đặt lịch riêng: lấy lịch đợt làm điểm xuất phát
        View base = view(round, department(departmentId));
        if (base.submissionStart() == null || base.scoringEnd() == null)
            throw new AppException(ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND);
        s =
                DepartmentRoundSchedule.builder()
                        .innovationRound(round)
                        .department(department(departmentId))
                        .submissionStart(base.submissionStart())
                        .submissionEnd(base.submissionEnd())
                        .scoringStart(base.scoringStart())
                        .scoringEnd(base.scoringEnd())
                        .build();
        round.getDepartmentSchedules().add(s);
        return s;
    }

    private void apply(
            DepartmentRoundSchedule s,
            LocalDate subStart,
            LocalDate subEnd,
            LocalDate scoreStart,
            LocalDate scoreEnd) {
        s.setSubmissionStart(subStart);
        s.setSubmissionEnd(subEnd);
        s.setScoringStart(scoreStart);
        s.setScoringEnd(scoreEnd);
        s.setUpdatedBy(actor().getPersonalId());
        s.setUpdatedAt(new Date());
    }

    /**
     * Lưu lịch và kéo lịch làm việc của các hội đồng Khoa đang hoạt động theo cửa sổ Chấm của khoa.
     */
    private View persist(InnovationRound round, DepartmentRoundSchedule s) {
        schedules.save(s);
        var window = new CouncilSchedule.Window(s.getScoringStart(), s.getScoringEnd());
        for (Council c : activeCouncils(round.getId(), s.departmentId())) {
            c.setStartDate(window.startDate());
            c.setEndDate(window.endDate());
            c.setFinishAt(window.finishAt());
            councils.save(c);
        }
        return view(round, s.getDepartment());
    }

    private List<Council> activeCouncils(String roundId, String departmentId) {
        return councils
                .findByInnovationRound_IdAndStatusIn(
                        roundId, EnumSet.of(CouncilStatus.NEW, CouncilStatus.IN_PROGRESS))
                .stream()
                .filter(
                        c ->
                                c.getReviewCouncilLevelEnum() == ReviewCouncilLevelEnum.KHOA
                                        && c.getDepartment() != null
                                        && c.getDepartment().getId().equals(departmentId))
                .toList();
    }

    View view(InnovationRound round, Department dept) {
        var frame = InnovationSchedule.facultyFrame(round);
        DepartmentRoundSchedule own = round.scheduleOf(dept.getId());
        LocalDate subStart, subEnd, scoreStart, scoreEnd;
        if (own != null) {
            subStart = own.getSubmissionStart();
            subEnd = own.getSubmissionEnd();
            scoreStart = own.getScoringStart();
            scoreEnd = own.getScoringEnd();
        } else {
            var phases =
                    round.getInnovationPhases() == null
                            ? List.<fit.iuh.innovation.entity.InnovationPhase>of()
                            : List.copyOf(round.getInnovationPhases());
            subStart =
                    phases.stream()
                            .filter(
                                    p ->
                                            p.getPhaseType() == PhaseTypeEnum.SUBMISSION
                                                    && p.getStartDate() != null)
                            .map(p -> InnovationSchedule.day(p.getStartDate()))
                            .min(Comparator.naturalOrder())
                            .orElse(null);
            subEnd =
                    phases.stream()
                            .filter(
                                    p ->
                                            p.getPhaseType() == PhaseTypeEnum.SUBMISSION
                                                    && p.getEndDate() != null)
                            .map(p -> InnovationSchedule.day(p.getEndDate()))
                            .max(Comparator.naturalOrder())
                            .orElse(null);
            scoreStart =
                    phases.stream()
                            .filter(
                                    p ->
                                            p.getPhaseType() == PhaseTypeEnum.SCORING
                                                    && p.getReviewCouncilLevel()
                                                            == ReviewCouncilLevelEnum.KHOA
                                                    && p.getStartDate() != null)
                            .map(p -> InnovationSchedule.day(p.getStartDate()))
                            .min(Comparator.naturalOrder())
                            .orElse(null);
            scoreEnd =
                    phases.stream()
                            .filter(
                                    p ->
                                            p.getPhaseType() == PhaseTypeEnum.SCORING
                                                    && p.getReviewCouncilLevel()
                                                            == ReviewCouncilLevelEnum.KHOA
                                                    && p.getEndDate() != null)
                            .map(p -> InnovationSchedule.day(p.getEndDate()))
                            .max(Comparator.naturalOrder())
                            .orElse(null);
        }
        return new View(
                dept.getId(),
                dept.getDepartmentName(),
                own != null,
                subStart,
                subEnd,
                scoreStart,
                scoreEnd,
                stage(subStart, subEnd, scoreStart, scoreEnd, InnovationSchedule.today()),
                frame == null ? null : frame.start(),
                frame == null ? null : frame.end(),
                activeCouncils(round.getId(), dept.getId()).size());
    }

    /** Giai đoạn của khoa vào ngày {@code today}; Nộp và Chấm có thể chồng nhau khi gia hạn nộp. */
    public static Stage stage(
            LocalDate subStart,
            LocalDate subEnd,
            LocalDate scoreStart,
            LocalDate scoreEnd,
            LocalDate today) {
        if (subStart == null || scoreEnd == null) return Stage.NOT_STARTED;
        boolean submitting = !today.isBefore(subStart) && subEnd != null && !today.isAfter(subEnd);
        boolean scoring =
                scoreStart != null && !today.isBefore(scoreStart) && !today.isAfter(scoreEnd);
        if (submitting && scoring) return Stage.SUBMISSION_AND_SCORING;
        if (scoring) return Stage.SCORING;
        if (submitting) return Stage.SUBMISSION;
        return today.isBefore(subStart)
                ? Stage.NOT_STARTED
                : today.isAfter(scoreEnd) ? Stage.FINISHED : Stage.SUBMISSION;
    }

    /** Đợt theo id. */
    private InnovationRound round(String roundId) {
        return rounds.findById(roundId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
    }

    /** Đợt theo id, chỉ nhận đợt đang hoạt động. */
    private InnovationRound editableRound(String roundId) {
        InnovationRound round = round(roundId);
        if (round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE)
            throw new AppException(
                    ErrorCode.INNOVATION_ROUND_CANNOT_BE_EDITED,
                    "Chỉ đặt lịch khoa cho đợt đang hoạt động.");
        return round;
    }

    /** Khoa theo id; quản trị khoa chỉ thao tác trên khoa mình. */
    private Department department(String departmentId) {
        Department dept =
                departments
                        .findById(departmentId)
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.INVALID_REQUEST, "Không tìm thấy khoa."));
        User actor = actor();
        if (!global(actor)
                && (actor.getDepartment() == null
                        || !actor.getDepartment().getId().equals(departmentId)))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ quản lý lịch của khoa mình.");
        return dept;
    }

    /** Người dùng đang đăng nhập. */
    private User actor() {
        String id = SecurityContextHolder.getContext().getAuthentication().getName();
        return users.findByPersonalId(id)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    /** Admin hoặc Phòng QLKH (quản lý lịch mọi khoa). */
    private static boolean global(User user) {
        return user.getRoles() != null
                && user.getRoles().stream()
                        .anyMatch(
                                r ->
                                        PredefinedRole.ADMIN_ROLE.equals(r.getName())
                                                || PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT.equals(
                                                        r.getName()));
    }
}
