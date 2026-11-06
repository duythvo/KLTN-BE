package fit.iuh.evaluation.seniority.repository;

import fit.iuh.evaluation.seniority.entity.ServicePeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ServicePeriodRepository extends JpaRepository<ServicePeriod, String> {

    List<ServicePeriod> findByUserIdOrderByStartDateAsc(String userId);

    List<ServicePeriod> findByPersonalIdOrderByStartDateAsc(String personalId);

    void deleteByUserId(String userId);
}

