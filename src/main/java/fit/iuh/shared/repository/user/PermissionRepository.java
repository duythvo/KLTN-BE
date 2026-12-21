package fit.iuh.shared.repository.user;

import fit.iuh.shared.entity.Permission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn quyền. */
@Repository
public interface PermissionRepository extends JpaRepository<Permission, String> {
    @Query(
            value =
                    """
				select p.*
				from permissions p
				where (:keyword is null or :keyword = ''
					or p.name ilike concat('%', :keyword, '%')
					or coalesce(p.description, '') ilike concat('%', :keyword, '%'))
				order by p.name
				""",
            countQuery =
                    """
				select count(*)
				from permissions p
				where (:keyword is null or :keyword = ''
					or p.name ilike concat('%', :keyword, '%')
					or coalesce(p.description, '') ilike concat('%', :keyword, '%'))
				""",
            nativeQuery = true)
    Page<Permission> searchPermissions(@Param("keyword") String keyword, Pageable pageable);
}
