package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDecisionRepository;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PartyCellReviewRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.repository.UnitEvaluationRepository;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.evaluation.voting.service.VotingService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Trang "Lộ trình quy trình": bước bắt buộc nào của người đang đăng nhập đã xong trong đợt (mã bước = id task ở FE).
 * Chỉ đọc. Không có @Transactional chung: mỗi kiểm tra chạy riêng, một kiểm tra lỗi / không có quyền → false, không kéo theo các bước khác.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowProgressService {

    private static final Set<PersonalEvaluationStatus> NOT_SUBMITTED =
            EnumSet.of(PersonalEvaluationStatus.DRAFT, PersonalEvaluationStatus.RETURNED);
    /** Đã nộp nhưng đơn vị chưa duyệt. */
    private static final Set<PersonalEvaluationStatus> WAITING_UNIT =
            EnumSet.of(PersonalEvaluationStatus.SUBMITTED, PersonalEvaluationStatus.PARTY_REVIEWED);

    private final EvaluationAccessPolicy access;
    private final UserRepository users;
    private final PersonalEvaluationRepository evaluations;
    private final PartyCellReviewRepository partyReviews;
    private final UnitEvaluationRepository unitEvaluations;
    private final EmulationDossierRepository dossiers;
    private final EmulationDecisionRepository decisions;
    private final VotingService voting;
    private final VoteCandidateRepository candidates;
    private final fit.iuh.shared.repository.department.DepartmentRepository departments;

    public Map<String, Boolean> progress(String periodId) {
        User me = access.currentUser();
        String dept = EvaluationAccessPolicy.departmentOf(me);
        boolean decided = check("task_5_1", () -> decisions.existsByPeriodId(periodId));

        Map<String, Boolean> out = new LinkedHashMap<>();
        // GĐ1: đã nộp phiếu tự đánh giá
        out.put("task_1_2", check("task_1_2", () -> evaluations.findByPeriodIdAndUserId(periodId, me.getId())
                .filter(e -> !NOT_SUBMITTED.contains(e.getStatus())).isPresent()));
        // GĐ2: chi bộ đã nhận xét mọi Đảng viên quản lý cần nhận xét (Mẫu 03)
        out.put("task_2_1", check("task_2_1", () -> partyDone(periodId, me)));
        // GĐ2: đơn vị đã duyệt hết phiếu đã nộp
        out.put("task_2_2", check("task_2_2", () -> unitReviewDone(periodId, dept)));
        // GĐ3: họp & bỏ phiếu đơn vị xong (người bỏ phiếu QR cũng xong khi cuộc họp kết thúc)
        boolean meeting = dept != null && check("task_3_1", () -> voting.meetingFinished(periodId, dept));
        out.put("task_3_1", meeting);
        out.put("task_3_4", meeting);
        out.put("task_3_2", dept != null && check("task_3_2", () -> unitEvaluations.findByPeriodIdAndDepartmentId(periodId, dept)
                .filter(u -> u.getStatus() != UnitEvaluationStatus.DRAFT).isPresent()));
        out.put("task_3_3", dept != null && check("task_3_3", () -> dossiers.findByPeriodIdAndDepartmentId(periodId, dept)
                .filter(d -> d.getStatus() != EmulationDossierStatus.DRAFT).isPresent()));
        // GĐ4: mọi hồ sơ đơn vị đã thông qua (hoặc đã ban hành QĐ); họp Hội đồng trường xong
        out.put("task_4_1", decided || check("task_4_1", () -> {
            var all = dossiers.findByPeriodId(periodId);
            return !all.isEmpty() && all.stream().allMatch(d -> d.getStatus() == EmulationDossierStatus.COUNCIL_APPROVED);
        }));
        out.put("task_4_2", decided || check("task_4_2", () -> voting.schoolVoteFinished(periodId)));
        out.put("task_5_1", decided);
        return out;
    }

    /** Một vòng bỏ phiếu đã chốt có hồ sơ của mình: loại vòng, lúc chốt, đạt hay không, tỷ lệ đồng ý (%). */
    public record VoteRound(String kind, java.util.Date closedAt, boolean passed, java.math.BigDecimal ratio) {}

    /** Hồ sơ của mình sau bước bình xét: các vòng bỏ phiếu, hồ sơ khoa lên trường, Hội đồng trường xem, quyết định. */
    /** Biên bản họp đơn vị đang chờ chính mình (thư ký cuộc họp) điền và ký. */
    public record PendingMinutes(String dossierId, String departmentName) {}

    public record Journey(List<VoteRound> rounds, String dossierStatus, java.util.Date dossierSubmittedAt,
                          boolean schoolReviewed, String decisionNumber, java.util.Date decisionSignDate, List<PendingMinutes> pendingMinutes) {}

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Journey journey(String periodId) {
        User me = access.currentUser();
        String dept = EvaluationAccessPolicy.departmentOf(me);
        var ev = evaluations.findByPeriodIdAndUserId(periodId, me.getId()).orElse(null);
        // chỉ vòng đã chốt mới có kết quả (cùng luật hiện số phiếu của phòng bỏ phiếu)
        List<VoteRound> rounds = ev == null ? List.of() : candidates.findByEvaluationId(ev.getId()).stream()
                .filter(c -> c.getSession() != null && (c.getSession().getStatus() == VoteSessionStatus.CLOSED
                        || c.getSession().getStatus() == VoteSessionStatus.PUBLISHED))
                .map(c -> new VoteRound(String.valueOf(c.getSession().getKind()), c.getSession().getClosedAt(),
                        Boolean.TRUE.equals(c.getIsPassed()), c.getVoteRatio()))
                .sorted(java.util.Comparator.comparing(VoteRound::closedAt, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        var dossier = dept == null ? null : dossiers.findByPeriodIdAndDepartmentId(periodId, dept).orElse(null);
        var decision = decisions.findByPeriodId(periodId).orElse(null);
        // thư ký cuộc họp do Trưởng khoa chọn: hồ sơ còn sửa được, chưa ký (hoặc ký rồi nhưng nội dung đã đổi)
        List<PendingMinutes> pendingMinutes = dossiers.findByPeriodId(periodId).stream()
                .filter(x -> me.getId().equals(x.getMeetingSecretaryId()))
                .filter(x -> x.getStatus() == EmulationDossierStatus.DRAFT || x.getStatus() == EmulationDossierStatus.RETURNED)
                .filter(x -> !fit.iuh.evaluation.service.impl.EmulationDossierServiceImpl.secretarySigned(x))
                .map(x -> new PendingMinutes(x.getId(), departments.findById(x.getDepartmentId()).map(fit.iuh.shared.entity.Department::getDepartmentName).orElse("")))
                .toList();
        return new Journey(rounds,
                dossier == null ? null : dossier.getStatus().name(),
                dossier == null ? null : dossier.getSubmittedAt(),
                ev != null && Boolean.TRUE.equals(ev.getSchoolReviewed()),
                decision == null ? null : decision.getDecisionNumber(),
                decision == null ? null : decision.getSignDate(), pendingMinutes);
    }

    private boolean partyDone(String periodId, User me) {
        Set<String> cells = access.partyCellsOf(me);
        if (cells.isEmpty()) return false;
        List<PersonalEvaluation> need = evaluations.findByPeriodIdAndPartyCellIdIn(periodId, cells).stream()
                .filter(e -> !NOT_SUBMITTED.contains(e.getStatus()))
                .filter(EvaluationAccessPolicy::needsPartyReview).toList();
        if (need.isEmpty()) return false; // chưa có hồ sơ nào để nhận xét → chưa tính là xong
        Set<String> reviewed = partyReviews.findByEvaluation_IdIn(need.stream().map(PersonalEvaluation::getId).toList()).stream()
                .map(r -> r.getEvaluation().getId()).collect(Collectors.toSet());
        return need.stream().allMatch(e -> reviewed.contains(e.getId()));
    }

    private boolean unitReviewDone(String periodId, String dept) {
        if (dept == null) return false;
        List<String> ids = users.findByDepartment_Id(dept).stream().map(User::getId).toList();
        if (ids.isEmpty()) return false;
        List<PersonalEvaluation> submitted = evaluations.findByPeriodIdAndUserIdIn(periodId, ids).stream()
                .filter(e -> !NOT_SUBMITTED.contains(e.getStatus())).toList();
        return !submitted.isEmpty() && submitted.stream().noneMatch(e -> WAITING_UNIT.contains(e.getStatus()));
    }

    private static boolean check(String step, BooleanSupplier s) {
        try {
            return s.getAsBoolean();
        } catch (RuntimeException e) {
            log.debug("workflow progress {}: {}", step, e.getMessage());
            return false;
        }
    }
}
