package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.SubCriteria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn mục con của tiêu chí. */
@Repository
public interface SubCriteriaRepository extends JpaRepository<SubCriteria, String> {}
