package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.PartyCellReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PartyCellReviewRepository extends JpaRepository<PartyCellReview, String> {
    Optional<PartyCellReview> findByEvaluation_Id(String evaluationId);
    List<PartyCellReview> findByEvaluation_IdIn(Collection<String> evaluationIds);
    List<PartyCellReview> findByPartyCellId(String partyCellId);
}

