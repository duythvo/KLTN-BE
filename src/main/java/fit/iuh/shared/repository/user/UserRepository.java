package fit.iuh.shared.repository.user;

import fit.iuh.shared.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn người dùng (tìm giảng viên, theo khoa, theo mã nhân sự). */
@Repository
public interface UserRepository extends JpaRepository<User, String> {
    @EntityGraph(attributePaths = "department")
    // giảng viên đang hoạt động; từ khóa rỗng thì liệt kê hết
    // (theo bảng chữ cái) để ô chọn hiện danh sách ngay khi bấm vào
    @Query(
            "select distinct u from User u join u.roles r where u.disabled = false and r.name = 'GIANG_VIEN' and (lower(u.fullName) like lower(concat('%', :keyword, '%')) or lower(u.personalId) like lower(concat('%', :keyword, '%'))) order by u.fullName")
    List<User> findCoauthorOptions(@Param("keyword") String keyword, Pageable pageable);

    boolean existsByPersonalId(String personalId);

    boolean existsByEmail(String email);

    List<User> findByDepartment_Id(String departmentId);

    Optional<User> findByDepartment_IdAndRoles_Name(String departmentId, String roleName);

    /** Mọi người có vai trò trong đơn vị. */
    List<User> findAllByDepartment_IdAndRoles_Name(String departmentId, String roleName);

    /**
     * Khoa đã có người khác (không phải personalId) giữ vai trò Quản trị viên khoa — mỗi khoa chỉ 1
     * người.
     */
    default boolean unitAdminTakenByOther(String departmentId, String personalId) {
        return departmentId != null
                && findAllByDepartment_IdAndRoles_Name(
                                departmentId,
                                fit.iuh.shared.constant.PredefinedRole.QUAN_TRI_VIEN_KHOA)
                        .stream()
                        .anyMatch(u -> !u.getPersonalId().equals(personalId));
    }

    /**
     * Tài khoản đang hoạt động kèm vai trò và đơn vị trong một truy vấn (tránh nạp vai trò từng
     * người).
     */
    @EntityGraph(attributePaths = {"roles", "department"})
    @Query("select u from User u where u.disabled = false")
    List<User> findActiveWithRoles();

    List<User> findByRoles_Name(String roleName);

    @Query(
            value =
                    """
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
            countQuery =
                    """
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
    Page<User> searchUsers(
            @Param("keyword") String keyword,
            @Param("departmentId") String departmentId,
            @Param("roleName") String roleName,
            Pageable pageable);

    // List<User> findByUsernameContainingIgnoreCaseOrPhoneNumberContaining(String username,
    // String phoneNumber);

    @EntityGraph(attributePaths = {"roles", "roles.permissions", "department"})
    Optional<User> findByPersonalId(String personalId);

    /**
     * Tài khoản kèm vai trò theo UUID hoặc mã nhân sự (xét điều kiện thi đua cho cả khoa một lượt).
     */
    @Query(
            "SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles WHERE u.id IN :keys OR u.personalId IN :keys")
    List<User> findWithRolesByIdOrPersonalIdIn(@Param("keys") java.util.Collection<String> keys);
}
