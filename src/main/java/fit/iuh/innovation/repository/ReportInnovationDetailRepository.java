package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.ReportInnovationDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReportInnovationDetailRepository extends JpaRepository<ReportInnovationDetail, String> {
}
