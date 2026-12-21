package fit.iuh.shared.repository.department;

import fit.iuh.shared.entity.Department;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn khoa / đơn vị. */
@Repository
public interface DepartmentRepository extends JpaRepository<Department, String> {
    boolean existsByDepartmentCode(String departmentCode);

    boolean existsByDepartmentName(String departmentName);

    Optional<Department> findByDepartmentCode(String departmentCode);

    @Query(
            value =
                    """
			select d.*
			from departments d
			where (:keyword is null or :keyword = ''
			   or d.department_name ilike concat('%', :keyword, '%')
			   or coalesce(d.department_code, '') ilike concat('%', :keyword, '%'))
			order by d.department_name
			""",
            countQuery =
                    """
			select count(*)
			from departments d
			where (:keyword is null or :keyword = ''
			   or d.department_name ilike concat('%', :keyword, '%')
			   or coalesce(d.department_code, '') ilike concat('%', :keyword, '%'))
			""",
            nativeQuery = true)
    Page<Department> searchDepartments(@Param("keyword") String keyword, Pageable pageable);
}
