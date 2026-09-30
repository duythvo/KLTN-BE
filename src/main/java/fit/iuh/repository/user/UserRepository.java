package fit.iuh.repository.user;

import fit.iuh.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.query.Param;

@Repository
public interface UserRepository extends JpaRepository<User,String> {
    boolean existsByPersonalId(String personalId);

    boolean existsByEmail(String email);

    List<User> findByDepartment_Id(String departmentId);

    Optional<User> findByDepartment_IdAndRoles_Name(String departmentId, String roleName);

    List<User> findByRoles_Name(String roleName);

        @Query(value = """
                        select distinct u.*
                        from users u
                        left join user_roles ur on ur.user_id = u.user_id
                        left join roles r on r.name = ur.role_name
                        where (:keyword is null or :keyword = ''
                             or u.personal_id ilike concat('%', :keyword, '%')
                             or coalesce(u.full_name, '') ilike concat('%', :keyword, '%')
                             or coalesce(u.email, '') ilike concat('%', :keyword, '%')
                             or coalesce(u.phone_number, '') ilike concat('%', :keyword, '%'))
                            and (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roleName is null or :roleName = '' or r.name = :roleName)
                        order by u.created_at desc
                        """,
                        countQuery = """
                        select count(distinct u.user_id)
                        from users u
                        left join user_roles ur on ur.user_id = u.user_id
                        left join roles r on r.name = ur.role_name
                        where (:keyword is null or :keyword = ''
                             or u.personal_id ilike concat('%', :keyword, '%')
                             or coalesce(u.full_name, '') ilike concat('%', :keyword, '%')
                             or coalesce(u.email, '') ilike concat('%', :keyword, '%')
                             or coalesce(u.phone_number, '') ilike concat('%', :keyword, '%'))
                            and (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roleName is null or :roleName = '' or r.name = :roleName)
                        """,
                        nativeQuery = true)
        Page<User> searchUsers(@Param("keyword") String keyword,
                                                     @Param("departmentId") String departmentId,
                                                     @Param("roleName") String roleName,
                                                     Pageable pageable);

    //List<User> findByUsernameContainingIgnoreCaseOrPhoneNumberContaining(String username, String phoneNumber);

    Optional<User> findByPersonalId(String personalId);

    /**
     * Login/refresh: lấy User kèm toàn bộ Roles + Permissions trong 1 câu SQL
     * (fetch-join, DISTINCT xử lý cartesian product của 2 collection Set).
     */
    @Query("""
            SELECT DISTINCT u FROM User u
            LEFT JOIN FETCH u.roles r
            LEFT JOIN FETCH r.permissions
            WHERE u.personalId = :personalId
            """)
    Optional<User> findByPersonalIdWithRolesAndPermissions(@Param("personalId") String personalId);
}
