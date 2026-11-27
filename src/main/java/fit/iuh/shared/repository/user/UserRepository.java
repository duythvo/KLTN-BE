package fit.iuh.shared.repository.user;

import fit.iuh.shared.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.query.Param;

@Repository
public interface UserRepository extends JpaRepository<User,String> {
    @EntityGraph(attributePaths = "department")
    // active lecturers; an empty keyword lists them all (alphabetically) so the picker can show a list on focus
    @Query("select distinct u from User u join u.roles r where u.disabled = false and r.name = 'GIANG_VIEN' and (lower(u.fullName) like lower(concat('%', :keyword, '%')) or lower(u.personalId) like lower(concat('%', :keyword, '%'))) order by u.fullName")
    List<User> findCoauthorOptions(@Param("keyword") String keyword, Pageable pageable);

    boolean existsByPersonalId(String personalId);

    boolean existsByEmail(String email);

    List<User> findByDepartment_Id(String departmentId);

    Optional<User> findByDepartment_IdAndRoles_Name(String departmentId, String roleName);

    /** Mọi người có vai trò trong đơn vị. */
    List<User> findAllByDepartment_IdAndRoles_Name(String departmentId, String roleName);

    /** Khoa đã có người khác (không phải personalId) giữ vai trò Quản trị viên khoa — mỗi khoa chỉ 1 người. */
    default boolean unitAdminTakenByOther(String departmentId, String personalId) {
        return departmentId != null && findAllByDepartment_IdAndRoles_Name(departmentId, fit.iuh.shared.constant.PredefinedRole.QUAN_TRI_VIEN_KHOA)
                .stream().anyMatch(u -> !u.getPersonalId().equals(personalId));
    }

    /** Id trưởng đơn vị đã gán (departments.head_user_id) còn hoạt động — không nạp cả bảng user. */
    @Query("select u.id from User u where u.disabled = false and u.department.headUserId = u.id")
    List<String> findActiveUnitHeadIds();

    /** Tài khoản đang hoạt động kèm vai trò và đơn vị trong một truy vấn (tránh nạp vai trò từng người). */
    @EntityGraph(attributePaths = {"roles", "department"})
    @Query("select u from User u where u.disabled = false")
    List<User> findActiveWithRoles();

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

    @EntityGraph(attributePaths = {"roles", "roles.permissions", "department"})
    Optional<User> findByPersonalId(String personalId);

    /** Id những người thuộc diện đánh giá (= User.isEvaluatedStaff()) và đã có đơn vị — không nạp cả bảng user. */
    @Query("select u.id from User u where u.disabled = false and (u.isEvaluationSubject is null or u.isEvaluationSubject = true) and u.department is not null"
            + " and (not exists (select 1 from User x join x.roles r where x = u and r.name in ('ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG', 'HOI_DONG_THI_DUA_TRUONG'))"
            + " or exists (select 1 from User y join y.roles g where y = u and g.name = 'GIANG_VIEN'))"
            + " and not exists (select 1 from User z join z.roles b where z = u and b.name = 'BI_THU_CHI_BO')")
    List<String> findEvaluatedStaffIds();

    /** Tài khoản kèm vai trò theo UUID hoặc mã nhân sự (xét điều kiện thi đua cho cả khoa một lượt). */
    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles WHERE u.id IN :keys OR u.personalId IN :keys")
    List<User> findWithRolesByIdOrPersonalIdIn(@Param("keys") java.util.Collection<String> keys);
}
