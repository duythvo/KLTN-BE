package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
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
            EnumSet.of(PersonalEvaluationStatus.SUBMITTED);

    private final EvaluationAccessPolicy access;
    private final UserRepository users;
    private final PersonalEvaluationRepository evaluations;
    private final UnitEvaluationRepository unitEvaluations;
    private final fit.iuh.evaluation.template.EesMainFormValues formValues;
    private final EmulationDossierRepository dossiers;
    private final VotingService voting;
    private final VoteCandidateRepository candidates;
    private final fit.iuh.shared.repository.department.DepartmentRepository departments;

    public Map<String, Boolean> progress(String periodId) {
        User me = access.currentUser();
        String dept = EvaluationAccessPolicy.departmentOf(me);

        Map<String, Boolean> out = new LinkedHashMap<>();
        // GĐ1: đã nộp phiếu tự đánh giá
        out.put("task_1_2", check("task_1_2", () -> evaluations.findByPeriodIdAndUserId(periodId, me.getId())
                .filter(e -> !NOT_SUBMITTED.contains(e.getStatus())).isPresent()));
        // GĐ2: đơn vị đã duyệt hết phiếu đã nộp
        out.put("task_2_2", check("task_2_2", () -> unitReviewDone(periodId, dept)));
        // GĐ3: họp & bỏ phiếu đơn vị xong (người bỏ phiếu QR cũng xong khi cuộc họp kết thúc)
        boolean meeting = dept != null && check("task_3_1", () -> voting.meetingFinished(periodId, dept));
        out.put("task_3_1", meeting);
        out.put("task_3_4", meeting);
        // đánh giá tập thể: đã lưu mức xếp loại đơn vị và phiếu Mẫu 07 (không chờ ký hoàn tất)
        out.put("task_3_2", dept != null && check("task_3_2", () -> unitEvaluations.findByPeriodIdAndDepartmentId(periodId, dept)
                .filter(u -> u.getStatus() != UnitEvaluationStatus.DRAFT
                        || (u.getProposedRating() != null && formValues.hasUnitCriteria(u))).isPresent()));
        out.put("task_3_3", dept != null && check("task_3_3", () -> dossiers.findByPeriodIdAndDepartmentId(periodId, dept)
                .filter(d -> d.getStatus() != EmulationDossierStatus.DRAFT).isPresent()));
        return out;
    }

    /** Một vòng bỏ phiếu đã chốt có hồ sơ của mình: loại vòng, lúc chốt, đạt hay không, tỷ lệ đồng ý (%). */
    public record VoteRound(String kind, java.util.Date closedAt, boolean passed, java.math.BigDecimal ratio) {}

    /** Hồ sơ của mình sau bước bình xét: các vòng bỏ phiếu, hồ sơ khoa lên trường, Hội đồng trường xem, quyết định. */
    /** Biên bản họp đơn vị đang chờ chính mình (thư ký cuộc họp) điền và ký. */

    public record Journey(List<VoteRound> rounds, String dossierStatus, java.util.Date dossierSubmittedAt) {}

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
        return new Journey(rounds,
                dossier == null ? null : dossier.getStatus().name(),
                dossier == null ? null : dossier.getSubmittedAt());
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
