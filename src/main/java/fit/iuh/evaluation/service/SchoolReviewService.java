package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDecisionRepository;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.evaluation.voting.repository.VoteSessionRepository;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;

/**
 * PHASE-15 ① — Nhà trường thẩm định hồ sơ một khoa: xem từng cá nhân (Mẫu 01/02, Mẫu 6), tự kiểm tra tiêu chuẩn,
 * nhóm CSTĐCS (A: trong suất 15% khoa đề nghị; B: đạt > 50% nhưng trượt suất), đánh giá mục IV Mẫu 01/02.
 */
public interface SchoolReviewService {
    public record CollectiveRequest(String dossierId, String schoolCriteriaJson, AnnualEvaluationRating rating, String ratingNote,
                                    String title, String titleNote) {}

    public record ApplyRequest(String dossierId, List<String> evaluationIds, String comment, AnnualEvaluationRating rating, String ratingNote) {}

    /**
     * Tiến độ thẩm định một đơn vị (trang cấp trường): status null = chưa nộp; people = cá nhân trong hồ sơ, withComment = đã có mục IV,
     * groupA / groupAReviewed = CSTĐCS khoa đề nghị / đã xem hồ sơ; collectiveDone = đã chấm Mẫu 07, xếp loại đơn vị và chốt danh hiệu tập thể.
     */
    public record UnitProgress(String departmentId, String departmentName, String dossierId, String status,
                               int people, int withComment, int groupA, int groupAReviewed, boolean collectiveDone) {}

    // ── ② Hội đồng trường: ứng viên nhóm B và số suất ──

    public record PoolCandidate(String evaluationId, String userId, String fullName, String personalId,
                                String departmentId, String departmentName, BigDecimal unitVoteRatio) {}

    /** ldtt: LĐTT được công nhận toàn trường; ceiling = floor(20% × ldtt); groupA: CSTĐCS khoa đề nghị; slots = ceiling − groupA. */
    public record Pool(boolean ready, List<String> pending, int ldtt, int ceiling, int groupA, int slots, List<PoolCandidate> candidates) {}

    public record IssueRequest(String periodId, String decisionNumber, String signerTitle, String summary, String signerName) {}

    List<UnitProgress> progress(String periodId);
    Map<String, BigDecimal> groupB(String periodId, String departmentId);
    Map<String, Object> get(String dossierId);
    Map<String, Object> apply(ApplyRequest r);
    Map<String, Object> markReviewed(String dossierId, String evaluationId, boolean reviewed);
    Pool pool(String periodId);
    Map<String, Object> getCollective(String dossierId);
    Map<String, Object> saveCollective(CollectiveRequest r);
    List<String> missing(String dossierId);
    Map<String, Object> conclude(String dossierId, boolean approve, String reason);
    Map<String, Object> finalList(String periodId);
    Map<String, Object> issue(IssueRequest r);
    Map<String, Object> decision(String periodId);
}
