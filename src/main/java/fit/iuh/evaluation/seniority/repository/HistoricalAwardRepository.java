package fit.iuh.evaluation.seniority.repository;

import fit.iuh.evaluation.seniority.entity.HistoricalAward;
import fit.iuh.evaluation.seniority.entity.enums.AdvancedAwardType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HistoricalAwardRepository extends JpaRepository<HistoricalAward, String> {

    List<HistoricalAward> findByUserIdOrderByAcademicYearAsc(String userId);

    List<HistoricalAward> findByPersonalIdOrderByAcademicYearAsc(String personalId);

    List<HistoricalAward> findByUserIdAndAwardType(String userId, AdvancedAwardType awardType);

    void deleteByUserId(String userId);
}

