package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.PaperBallotResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaperBallotResultRepository extends JpaRepository<PaperBallotResult, String> {
    List<PaperBallotResult> findByPeriodId(String periodId);
    List<PaperBallotResult> findByPeriodIdAndDepartmentId(String periodId, String departmentId);
    Optional<PaperBallotResult> findByNominationId(String nominationId);
}

