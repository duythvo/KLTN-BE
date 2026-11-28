package fit.iuh.evaluation.council;

import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.event.NotifyEvent;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.service.EmulationDossierService;
import fit.iuh.evaluation.voting.entity.Ballot;
import fit.iuh.evaluation.voting.entity.VoteCandidate;
import fit.iuh.evaluation.voting.entity.VoteParticipation;
import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.BallotRepository;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.evaluation.voting.repository.VoteParticipationRepository;
import fit.iuh.evaluation.voting.repository.VoteSessionRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * GĐ3 Công bố (2026-11-27): TC-HC lập Hội đồng trường (chốt thành viên, không sửa), mỗi khoa đã nộp hồ sơ là một phiên bỏ phiếu kín
 * (Đồng ý / Không đồng ý). Duyệt khi Đồng ý ≥ 50% số phiếu đã bỏ; 0 phiếu = từ chối.
 * Đủ mọi thành viên bỏ phiếu cho một khoa → chốt khoa đó ngay (ngày quyết định = hôm đó); còn thiếu → chốt khi hết hạn công bố
 * (ngày quyết định = ngày hết hạn). Khoa không có phiên (chưa lập hội đồng) cũng bị từ chối khi hết hạn.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SchoolCouncilService {

    /** Thành viên hội đồng là tạm thời theo đợt (2026-11-27): chọn được mọi tài khoản đang hoạt động trừ quản trị hệ thống. */
    private static boolean selectable(User u) {
        return !u.isDisabled() && (u.getRoles() == null || u.getRoles().stream().noneMatch(r -> "ADMIN".equals(r.getName())));
    }
    private static final Set<EmulationDossierStatus> PENDING = EnumSet.of(EmulationDossierStatus.SUBMITTED, EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION);
    private static final Set<EmulationDossierStatus> SHOWN = EnumSet.of(EmulationDossierStatus.SUBMITTED,
            EmulationDossierStatus.PENDING_COUNCIL_EXCEPTION, EmulationDossierStatus.COUNCIL_APPROVED, EmulationDossierStatus.RETURNED);
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String SYSTEM = "SYSTEM";

    private final SchoolCouncilRepository councils;
    private final EvaluationPeriodRepository periods;
    private final EmulationDossierRepository dossiers;
    private final VoteSessionRepository sessions;
    private final VoteCandidateRepository candidates;
    private final VoteParticipationRepository participations;
    private final BallotRepository ballots;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final EvaluationAccessPolicy access;
    private final EmulationDossierService dossierService;
    private final ApplicationEventPublisher events;

    @PersistenceContext
    private EntityManager em;

    public record Member(String id, String fullName, String departmentName) {}

    public record CreateRequest(String name, List<String> memberIds) {}

    /** Đang trong GĐ3: đợt mở, đã qua hạn nộp đơn vị, chưa tới hạn công bố. */
    static boolean publishPhaseOpen(EvaluationPeriod p, Date now) {
        return p.getStatus() == PeriodStatus.OPEN && p.getEndDate() != null && p.getUnitDeadline() != null
                && !p.getUnitDeadline().after(now) && p.getEndDate().after(now);
    }

    /** Duyệt khi Đồng ý ≥ 50% số phiếu đã bỏ; không có phiếu nào thì từ chối. */
    static boolean approved(int agree, int disagree) {
        int cast = agree + disagree;
        return cast > 0 && agree * 2 >= cast;
    }

    // ── TC-HC ──

    @Transactional(readOnly = true)
    public List<Member> memberCandidates() {
        requireSchool();
        return users.findActiveWithRoles().stream().filter(SchoolCouncilService::selectable).map(this::member)
                .sorted(Comparator.comparing(Member::fullName, Comparator.nullsLast(String::compareTo))).toList();
    }

    @Transactional
    public Map<String, Object> create(String periodId, CreateRequest req) {
        requireSchool();
        EvaluationPeriod period = period(periodId);
        Date now = new Date();
        if (!publishPhaseOpen(period, now))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ lập Hội đồng trường trong giai đoạn Công bố.");
        if (councils.findByPeriodId(periodId).isPresent())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đợt đã có Hội đồng trường — thành viên đã chốt, không sửa được.");
        String name = req == null || req.name() == null ? "" : req.name().trim();
        if (name.isEmpty() || name.length() > 255) throw new AppException(ErrorCode.INVALID_REQUEST, "Nhập tên hội đồng (tối đa 255 ký tự).");
        Set<String> ids = new LinkedHashSet<>(req.memberIds() == null ? List.of() : req.memberIds());
        ids.remove(null);
        if (ids.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn ít nhất một thành viên hội đồng.");
        List<User> members = new ArrayList<>();
        for (String id : ids) {
            User u = users.findById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy thành viên: " + id));
            if (!selectable(u))
                throw new AppException(ErrorCode.INVALID_REQUEST, u.getFullName() + " không chọn được (tài khoản bị khoá hoặc là quản trị hệ thống).");
            members.add(u);
        }
        User me = access.currentUser();
        SchoolCouncil council = councils.save(SchoolCouncil.builder().periodId(periodId).name(name)
                .createdBy(me.getPersonalId()).createdAt(now).memberIds(new LinkedHashSet<>(ids)).build());

        for (EmulationDossier d : dossiers.findByPeriodId(periodId)) {
            if (!PENDING.contains(d.getStatus())) continue;
            String deptName = departments.findById(d.getDepartmentId()).map(Department::getDepartmentName).orElse(d.getDepartmentId());
            VoteSession s = sessions.save(VoteSession.builder()
                    .periodId(periodId).departmentId(d.getDepartmentId()).kind(VoteSessionKind.SCHOOL_UNIT)
                    .academicYear(period.getAcademicYear()).title("Hội đồng trường — duyệt " + deptName)
                    .status(VoteSessionStatus.OPENED).openedAt(now).expiresAt(period.getEndDate())
                    .passingRatio(new BigDecimal("50.00")).totalEligibleVoters(ids.size()).totalParticipatedVoters(0)
                    .mode("ELECTRONIC").createdBy(me.getPersonalId()).createdAt(now).build());
            candidates.save(VoteCandidate.builder().session(s).nominationId(d.getId())
                    .nomineeId(d.getDepartmentId()).nomineeName(deptName)
                    .departmentId(d.getDepartmentId()).departmentName(deptName)
                    .awardTitle("DUYET_DON_VI").isPassed(null).orderIndex(1).build());
        }
        events.publishEvent(NotifyEvent.toUsers(members.stream().map(User::getId).toList(), "VOTE_OPENED",
                "Bạn là thành viên " + council.getName(),
                "Bỏ phiếu duyệt hồ sơ các khoa (" + period.getName() + ") đến hết ngày " + day(period.getEndDate()) + ".",
                "/evaluation/school-council", "SCHOOL_COUNCIL:" + council.getId()));
        return view(periodId);
    }

    // ── Xem / bỏ phiếu ──

    @Transactional
    public Map<String, Object> view(String periodId) {
        // chi tiết đợt: TC-HC / admin, hoặc thành viên Hội đồng trường của chính đợt này (người khác chỉ xem lịch sử của mình)
        if (!access.isSchool() && !access.isCouncilMemberOf(periodId))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Bạn không thuộc Hội đồng trường của đợt này.");
        EvaluationPeriod period = period(periodId);
        closeExpired(period);
        User me = access.currentUser();
        Date now = new Date();
        SchoolCouncil council = councils.findByPeriodId(periodId).orElse(null);
        boolean member = council != null && council.getMemberIds().contains(me.getId());

        Map<String, VoteSession> byDept = new HashMap<>();
        sessions.findByPeriodIdOrderByCreatedAtDesc(periodId).stream()
                .filter(s -> s.getKind() == VoteSessionKind.SCHOOL_UNIT).forEach(s -> byDept.putIfAbsent(s.getDepartmentId(), s));
        List<Map<String, Object>> units = new ArrayList<>();
        for (EmulationDossier d : dossiers.findByPeriodId(periodId)) {
            if (!SHOWN.contains(d.getStatus()) || d.getSubmittedAt() == null) continue;
            VoteSession s = byDept.get(d.getDepartmentId());
            VoteCandidate c = s == null ? null : candidates.findBySessionIdOrderByOrderIndexAsc(s.getId()).stream().findFirst().orElse(null);
            boolean decided = !PENDING.contains(d.getStatus());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("dossierId", d.getId());
            row.put("departmentId", d.getDepartmentId());
            row.put("departmentName", departments.findById(d.getDepartmentId()).map(Department::getDepartmentName).orElse(d.getDepartmentId()));
            row.put("proposalNumber", d.getProposalNumber());
            row.put("submittedAt", d.getSubmittedAt());
            row.put("result", d.getStatus() == EmulationDossierStatus.COUNCIL_APPROVED ? "APPROVED"
                    : d.getStatus() == EmulationDossierStatus.RETURNED ? "REJECTED" : s == null ? "WAITING" : "VOTING");
            row.put("sessionId", s == null ? null : s.getId());
            row.put("votesCast", s == null ? 0 : s.getTotalParticipatedVoters());
            row.put("memberCount", council == null ? 0 : council.getMemberIds().size());
            // kết quả kiểm phiếu chỉ hiện khi đã chốt (phiếu kín)
            row.put("agree", decided && c != null ? c.getAgreeVotes() : null);
            row.put("disagree", decided && c != null ? c.getDisagreeVotes() : null);
            row.put("ratio", decided && c != null ? c.getVoteRatio() : null);
            row.put("decidedAt", s == null ? null : s.getClosedAt());
            boolean voted = s != null && participations.existsBySessionIdAndVoterId(s.getId(), me.getPersonalId());
            row.put("hasVoted", voted);
            row.put("canVote", member && !voted && s != null && s.getStatus() == VoteSessionStatus.OPENED && publishPhaseOpen(period, now));
            units.add(row);
        }
        units.sort(Comparator.comparing(r -> String.valueOf(r.get("departmentName"))));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("periodId", period.getId());
        out.put("periodName", period.getName());
        out.put("phaseStart", period.getUnitDeadline());
        out.put("phaseEnd", period.getEndDate());
        out.put("phaseOpen", publishPhaseOpen(period, now));
        out.put("canCreate", access.isSchool() && council == null && publishPhaseOpen(period, now));
        out.put("isMember", member);
        if (council != null) {
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("id", council.getId());
            c.put("name", council.getName());
            c.put("createdAt", council.getCreatedAt());
            c.put("members", council.getMemberIds().stream().map(id -> users.findById(id).map(this::member)
                    .orElse(new Member(id, id, null))).toList());
            out.put("council", c);
        } else out.put("council", null);
        out.put("units", units);
        return out;
    }

    @Transactional
    public Map<String, Object> vote(String sessionId, boolean agree) {
        VoteSession s = em.find(VoteSession.class, sessionId, LockModeType.PESSIMISTIC_WRITE);
        if (s == null || s.getKind() != VoteSessionKind.SCHOOL_UNIT)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy phiên duyệt khoa.");
        EvaluationPeriod period = period(s.getPeriodId());
        SchoolCouncil council = councils.findByPeriodId(s.getPeriodId())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Đợt chưa có Hội đồng trường."));
        User me = access.currentUser();
        if (!council.getMemberIds().contains(me.getId()))
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ thành viên Hội đồng trường đã chốt mới được bỏ phiếu.");
        if (!publishPhaseOpen(period, new Date())) {
            closeExpired(period);
            throw new AppException(ErrorCode.INVALID_REQUEST, "Đã hết hạn công bố — không bỏ phiếu được.");
        }
        if (s.getStatus() != VoteSessionStatus.OPENED) throw new AppException(ErrorCode.INVALID_REQUEST, "Khoa này đã được chốt kết quả.");
        if (participations.existsBySessionIdAndVoterId(s.getId(), me.getPersonalId()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Bạn đã bỏ phiếu cho khoa này — không sửa được.");
        VoteCandidate c = candidates.findBySessionIdOrderByOrderIndexAsc(s.getId()).stream().findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Phiên duyệt khoa không có khoa."));

        participations.save(VoteParticipation.builder().sessionId(s.getId()).voterId(me.getPersonalId())
                .voterName(me.getFullName()).votedAt(new Date()).build());
        ballots.save(Ballot.builder().sessionId(s.getId()).candidateId(c.getId()).nomineeId(c.getNomineeId())
                .voteChoice(agree ? VoteChoice.AGREE : VoteChoice.DISAGREE).build());
        s.setTotalParticipatedVoters((int) participations.countBySessionId(s.getId()));
        sessions.save(s);
        // đủ mọi thành viên → chốt khoa ngay
        if (s.getTotalParticipatedVoters() >= council.getMemberIds().size()) decide(s, LocalDate.now(VN), me.getPersonalId());
        return view(s.getPeriodId());
    }

    // ── Chốt ──

    /** Hết hạn công bố: chốt mọi khoa còn chờ (ngày quyết định = ngày hết hạn). An toàn khi gọi nhiều lần. */
    @Transactional
    public void closeExpired(EvaluationPeriod period) {
        if (period.getEndDate() == null || period.getEndDate().after(new Date())) return;
        LocalDate day = period.getEndDate().toInstant().atZone(VN).toLocalDate();
        for (VoteSession s : sessions.findByPeriodIdOrderByCreatedAtDesc(period.getId())) {
            if (s.getKind() != VoteSessionKind.SCHOOL_UNIT || s.getStatus() != VoteSessionStatus.OPENED) continue;
            decide(em.find(VoteSession.class, s.getId(), LockModeType.PESSIMISTIC_WRITE), day, SYSTEM);
        }
        // khoa không có phiên (chưa lập hội đồng) = 0 phiếu → Trường từ chối
        for (EmulationDossier d : dossiers.findByPeriodId(period.getId()))
            if (PENDING.contains(d.getStatus())) dossierService.applySchoolDecision(d.getId(), false, day, SYSTEM);
    }

    /** Tác vụ định kỳ trong GĐ3: báo TC-HC lập hội đồng (một lần); nhắc thành viên còn khoa chưa bỏ phiếu (mỗi ngày một lần). */
    @Transactional(readOnly = true)
    public void remind(EvaluationPeriod period) {
        SchoolCouncil council = councils.findByPeriodId(period.getId()).orElse(null);
        if (council == null) {
            events.publishEvent(NotifyEvent.to(NotifyEvent.Audience.ROLE, "ADMIN_TCHC", "STAGE_STARTED",
                    "Giai đoạn Công bố: lập Hội đồng trường",
                    period.getName() + " — lập Hội đồng trường để duyệt hồ sơ các khoa trước hết ngày " + day(period.getEndDate())
                            + ". Khoa không có phiếu sẽ bị tính là Trường từ chối.",
                    "/evaluation/school-council", "SCHOOL_COUNCIL_NEEDED:" + period.getId()));
            return;
        }
        List<VoteSession> open = sessions.findByPeriodIdOrderByCreatedAtDesc(period.getId()).stream()
                .filter(s -> s.getKind() == VoteSessionKind.SCHOOL_UNIT && s.getStatus() == VoteSessionStatus.OPENED).toList();
        if (open.isEmpty()) return;
        String today = LocalDate.now(VN).toString();
        for (String id : council.getMemberIds()) {
            String pid = users.findById(id).map(User::getPersonalId).orElse(null);
            long left = open.stream().filter(s -> !participations.existsBySessionIdAndVoterId(s.getId(), pid)).count();
            if (left == 0) continue;
            events.publishEvent(NotifyEvent.toUsers(List.of(id), "STAGE_STARTED", "Còn " + left + " khoa chưa bỏ phiếu",
                    "Hội đồng trường — hạn bỏ phiếu đến hết ngày " + day(period.getEndDate()) + ".",
                    "/evaluation/school-council", "SCHOOL_COUNCIL_REMIND:" + period.getId() + ":" + today));
        }
    }

    private void decide(VoteSession s, LocalDate day, String by) {
        if (s == null || s.getStatus() != VoteSessionStatus.OPENED) return;
        int agree = 0, disagree = 0;
        for (Object[] row : ballots.countVotesGroupedByCandidateAndChoice(s.getId())) {
            int n = ((Long) row[2]).intValue();
            if (row[1] == VoteChoice.AGREE) agree += n;
            else if (row[1] == VoteChoice.DISAGREE) disagree += n;
        }
        boolean ok = approved(agree, disagree);
        int cast = agree + disagree;
        VoteCandidate c = candidates.findBySessionIdOrderByOrderIndexAsc(s.getId()).stream().findFirst().orElse(null);
        if (c != null) {
            c.setAgreeVotes(agree);
            c.setDisagreeVotes(disagree);
            c.setAbstainVotes(0);
            c.setVoteRatio(cast == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(agree * 100.0 / cast).setScale(2, RoundingMode.HALF_UP));
            c.setIsPassed(ok);
            candidates.save(c);
        }
        s.setStatus(VoteSessionStatus.CLOSED);
        s.setClosedAt(new Date());
        s.setAttendeeCount(cast);
        sessions.save(s);
        if (c != null && c.getNominationId() != null) dossierService.applySchoolDecision(c.getNominationId(), ok, day, by);
        log.info("Hội đồng trường chốt {}: {} ({}/{} đồng ý).", s.getTitle(), ok ? "duyệt" : "từ chối", agree, cast);
    }

    private Member member(User u) {
        return new Member(u.getId(), u.getFullName(), u.getDepartment() == null ? null : u.getDepartment().getDepartmentName());
    }

    /**
     * Lịch sử tham gia Hội đồng trường của người đang đăng nhập: mỗi đợt mình là thành viên — tên hội đồng, số khoa,
     * kết quả, mình đã bỏ phiếu bao nhiêu khoa (phiếu kín: không lưu mình chọn gì). Còn hay hết GĐ3 đều xem được.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> myHistory() {
        User me = access.currentUser();
        List<Map<String, Object>> out = new ArrayList<>();
        for (SchoolCouncil c : councils.findByMember(me.getId())) {
            EvaluationPeriod p = periods.findById(c.getPeriodId()).orElse(null);
            if (p == null) continue;
            List<VoteSession> units = sessions.findByPeriodIdOrderByCreatedAtDesc(p.getId()).stream()
                    .filter(x -> x.getKind() == VoteSessionKind.SCHOOL_UNIT).toList();
            long voted = units.stream().filter(x -> participations.existsBySessionIdAndVoterId(x.getId(), me.getPersonalId())).count();
            long approvedUnits = 0, rejectedUnits = 0;
            for (VoteSession x : units) {
                if (x.getStatus() != VoteSessionStatus.CLOSED) continue;
                Boolean passed = candidates.findBySessionIdOrderByOrderIndexAsc(x.getId()).stream().findFirst().map(VoteCandidate::getIsPassed).orElse(null);
                if (Boolean.TRUE.equals(passed)) approvedUnits++; else if (Boolean.FALSE.equals(passed)) rejectedUnits++;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("periodId", p.getId());
            row.put("periodName", p.getName());
            row.put("academicYear", p.getAcademicYear());
            row.put("councilName", c.getName());
            row.put("createdAt", c.getCreatedAt());
            row.put("phaseEnd", p.getEndDate());
            row.put("active", publishPhaseOpen(p, new Date()));
            row.put("unitCount", units.size());
            row.put("votedCount", voted);
            row.put("approvedCount", approvedUnits);
            row.put("rejectedCount", rejectedUnits);
            out.add(row);
        }
        return out;
    }

    private void requireSchool() {
        if (!access.isSchool()) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ Phòng TC-HC lập Hội đồng trường.");
    }

    private EvaluationPeriod period(String id) {
        return periods.findById(id).orElseThrow(() -> new AppException(ErrorCode.PERIOD_NOT_FOUND));
    }

    private static String day(Date d) {
        return d == null ? "" : d.toInstant().atZone(VN).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
}
