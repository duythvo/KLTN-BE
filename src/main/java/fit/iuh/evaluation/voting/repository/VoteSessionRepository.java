package fit.iuh.evaluation.voting.repository;

import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VoteSessionRepository extends JpaRepository<VoteSession, String> {

    List<VoteSession> findByPeriodIdOrderByCreatedAtDesc(String periodId);

    Optional<VoteSession> findByPeriodIdAndStatus(String periodId, VoteSessionStatus status);

    List<VoteSession> findAllByOrderByCreatedAtDesc();

    Optional<VoteSession> findFirstByPeriodIdAndDepartmentIdOrderByCreatedAtDesc(String periodId, String departmentId);

    /** Vòng gần nhất của đơn vị (departmentId = null: vòng Hội đồng trường), bỏ qua vòng đã huỷ (PHASE-12 H8). */
    @org.springframework.data.jpa.repository.Query("select s from VoteSession s where s.periodId = :periodId"
            + " and (s.departmentId = :departmentId or (:departmentId is null and s.departmentId is null))"
            + " and s.kind = :kind and s.status <> fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.CANCELLED order by s.createdAt desc limit 1")
    Optional<VoteSession> findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind);

    List<VoteSession> findByStatus(VoteSessionStatus status);

    Optional<VoteSession> findFirstByJoinCodeAndStatus(String joinCode, VoteSessionStatus status);
}

