package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PersonalEvaluationRepository extends JpaRepository<PersonalEvaluation, String> {
    Optional<PersonalEvaluation> findByPeriodIdAndUserId(String periodId, String userId);
    List<PersonalEvaluation> findByPeriodId(String periodId);
    List<PersonalEvaluation> findByUserIdOrderByCreatedAtDesc(String userId);
    List<PersonalEvaluation> findByPeriodIdAndPartyCellId(String periodId, String partyCellId);
    List<PersonalEvaluation> findByPeriodIdAndPartyCellIdIn(String periodId, java.util.Collection<String> partyCellIds);
    List<PersonalEvaluation> findByPeriodIdAndUserIdIn(String periodId, List<String> userIds);
    List<PersonalEvaluation> findByPeriodIdAndStatus(String periodId, PersonalEvaluationStatus status);
    boolean existsByPeriodIdAndUserId(String periodId, String userId);

    java.util.Optional<PersonalEvaluation> findFirstByUserId(String userId);
}
