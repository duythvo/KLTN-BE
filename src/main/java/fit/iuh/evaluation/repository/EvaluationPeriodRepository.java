package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EvaluationPeriodRepository extends JpaRepository<EvaluationPeriod, String> {
    Optional<EvaluationPeriod> findByAcademicYear(String academicYear);
    boolean existsByAcademicYear(String academicYear);
    List<EvaluationPeriod> findByStatus(PeriodStatus status);
    Optional<EvaluationPeriod> findFirstByStatusOrderByStartDateDesc(PeriodStatus status);
}
