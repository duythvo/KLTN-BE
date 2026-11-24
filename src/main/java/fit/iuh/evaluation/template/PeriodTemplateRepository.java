package fit.iuh.evaluation.template;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PeriodTemplateRepository extends JpaRepository<PeriodTemplate, String> {
    List<PeriodTemplate> findByPeriodId(String periodId);

    Optional<PeriodTemplate> findByPeriodIdAndFormCode(String periodId, String formCode);

    boolean existsByTemplateId(String templateId);
}
