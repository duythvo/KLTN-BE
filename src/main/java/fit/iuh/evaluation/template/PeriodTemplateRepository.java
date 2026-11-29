package fit.iuh.evaluation.template;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PeriodTemplateRepository extends JpaRepository<PeriodTemplate, String> {
    @EntityGraph(attributePaths = {"version", "version.formTemplate"})
    List<PeriodTemplate> findByPeriodId(String periodId);

    @EntityGraph(attributePaths = {"version", "version.formTemplate"})
    Optional<PeriodTemplate> findByPeriodIdAndFormCode(String periodId, String formCode);
}
