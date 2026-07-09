package fit.iuh.repository;

import fit.iuh.entity.SubCriteria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SubCriteriaRepository extends JpaRepository<SubCriteria, String> {
}
