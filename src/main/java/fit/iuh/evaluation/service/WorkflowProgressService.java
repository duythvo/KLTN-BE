package fit.iuh.evaluation.service;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDecisionRepository;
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
public interface WorkflowProgressService {
    /** Một vòng bỏ phiếu đã chốt có hồ sơ của mình: loại vòng, lúc chốt, đạt hay không, tỷ lệ đồng ý (%). */
    public record VoteRound(String kind, java.util.Date closedAt, boolean passed, java.math.BigDecimal ratio) {}

    /** Hồ sơ của mình sau bước bình xét: các vòng bỏ phiếu, hồ sơ khoa lên trường, Hội đồng trường xem, quyết định. */
    /** Biên bản họp đơn vị đang chờ chính mình (thư ký cuộc họp) điền và ký. */

    public record Journey(List<VoteRound> rounds, String dossierStatus, java.util.Date dossierSubmittedAt,
                          boolean schoolReviewed, String decisionNumber, java.util.Date decisionSignDate) {}

    Map<String, Boolean> progress(String periodId);
    Journey journey(String periodId);
}
