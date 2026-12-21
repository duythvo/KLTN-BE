package fit.iuh.shared.repository.user;

import fit.iuh.shared.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn vai trò. */
@Repository
public interface RoleRepository extends JpaRepository<Role, String> {
    @Query(
            value =
                    """
				select r.*
				from roles r
				where (:keyword is null or :keyword = ''
					or r.name ilike concat('%', :keyword, '%')
					or coalesce(r.description, '') ilike concat('%', :keyword, '%'))
				order by r.name
				""",
            countQuery =
                    """
				select count(*)
				from roles r
				where (:keyword is null or :keyword = ''
					or r.name ilike concat('%', :keyword, '%')
					or coalesce(r.description, '') ilike concat('%', :keyword, '%'))
				""",
            nativeQuery = true)
    Page<Role> searchRoles(@Param("keyword") String keyword, Pageable pageable);
}
