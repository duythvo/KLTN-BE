package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.PersonalCv;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PersonalCvRepository extends JpaRepository<PersonalCv, String> {
    Optional<PersonalCv> findByEvaluation_Id(String evaluationId);
    Optional<PersonalCv> findByUserIdAndAcademicYear(String userId, String academicYear);
}

