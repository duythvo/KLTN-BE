package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.MonthlyRating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MonthlyRatingRepository extends JpaRepository<MonthlyRating, String> {
    List<MonthlyRating> findByUserIdAndPeriodIdOrderByMonthAsc(String userId, String periodId);
    List<MonthlyRating> findByUserIdInAndPeriodIdOrderByMonthAsc(Collection<String> userIds, String periodId);
    List<MonthlyRating> findByPeriodId(String periodId);
    boolean existsByUserIdAndPeriodIdAndMonthAndYear(String userId, String periodId, Integer month, Integer year);
    Optional<MonthlyRating> findByUserIdAndPeriodIdAndMonthAndYear(String userId, String periodId, Integer month, Integer year);
}
