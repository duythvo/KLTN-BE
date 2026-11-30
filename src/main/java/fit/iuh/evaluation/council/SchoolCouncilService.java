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
public interface SchoolCouncilService {
    public record Member(String id, String fullName, String departmentName) {}

    public record CreateRequest(String name, List<String> memberIds) {}

    List<Member> memberCandidates();
    Map<String, Object> create(String periodId, CreateRequest req);
    Map<String, Object> view(String periodId);
    Map<String, Object> vote(String sessionId, boolean agree);
    /** Hết hạn công bố: chốt mọi khoa còn chờ (ngày quyết định = ngày hết hạn). An toàn khi gọi nhiều lần. */
    void closeExpired(EvaluationPeriod period);
    /** Tác vụ định kỳ trong GĐ3: báo TC-HC lập hội đồng (một lần); nhắc thành viên còn khoa chưa bỏ phiếu (mỗi ngày một lần). */
    void remind(EvaluationPeriod period);
    /**
     * Lịch sử tham gia Hội đồng trường của người đang đăng nhập: mỗi đợt mình là thành viên — tên hội đồng, số khoa,
     * kết quả, mình đã bỏ phiếu bao nhiêu khoa (phiếu kín: không lưu mình chọn gì). Còn hay hết GĐ3 đều xem được.
     */
    List<Map<String, Object>> myHistory();
}
