package fit.iuh.repository;

import fit.iuh.entity.ReportInnovationDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportInnovationDetailRepository extends JpaRepository<ReportInnovationDetail, String> {
}
