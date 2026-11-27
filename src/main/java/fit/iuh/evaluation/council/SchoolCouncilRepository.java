package fit.iuh.evaluation.council;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SchoolCouncilRepository extends JpaRepository<SchoolCouncil, String> {
    Optional<SchoolCouncil> findByPeriodId(String periodId);
}
