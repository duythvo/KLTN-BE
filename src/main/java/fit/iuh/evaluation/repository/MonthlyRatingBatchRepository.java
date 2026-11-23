package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.MonthlyRatingBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MonthlyRatingBatchRepository extends JpaRepository<MonthlyRatingBatch, String> {

    List<MonthlyRatingBatch> findByPeriodIdOrderBySubmittedAtDesc(String periodId);

    List<MonthlyRatingBatch> findByPeriodIdAndStatus(String periodId, MonthlyRatingBatch.Status status);

    List<MonthlyRatingBatch> findByPeriodIdAndDepartmentIdOrderBySubmittedAtDesc(String periodId, String departmentId);

    List<MonthlyRatingBatch> findByPeriodIdAndDepartmentIdAndStatus(String periodId, String departmentId, MonthlyRatingBatch.Status status);
}
