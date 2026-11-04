package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.UnitEvaluation;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UnitEvaluationRepository extends JpaRepository<UnitEvaluation, String> {

    Optional<UnitEvaluation> findByPeriodIdAndDepartmentId(String periodId, String departmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UnitEvaluation u WHERE u.period.id = :periodId AND u.departmentId = :departmentId")
    Optional<UnitEvaluation> findByPeriodIdAndDepartmentIdWithLock(
            @Param("periodId") String periodId,
            @Param("departmentId") String departmentId
    );

    List<UnitEvaluation> findByPeriodId(String periodId);

    List<UnitEvaluation> findByPeriodIdAndStatus(String periodId, UnitEvaluationStatus status);
}

