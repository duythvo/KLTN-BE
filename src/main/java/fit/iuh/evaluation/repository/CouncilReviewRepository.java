package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.CouncilReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CouncilReviewRepository extends JpaRepository<CouncilReview, String> {
    List<CouncilReview> findByPeriodId(String periodId);
    List<CouncilReview> findByPeriodIdAndDepartmentId(String periodId, String departmentId);
    Optional<CouncilReview> findByDossierId(String dossierId);
}

