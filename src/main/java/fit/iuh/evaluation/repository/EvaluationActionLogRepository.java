package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EvaluationActionLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EvaluationActionLogRepository extends JpaRepository<EvaluationActionLog, String> {
    List<EvaluationActionLog> findByEvaluationIdOrderByCreatedAtAsc(String evaluationId);
}
