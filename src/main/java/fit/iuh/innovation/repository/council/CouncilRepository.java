package fit.iuh.innovation.repository.council;

import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn hội đồng (tìm kiếm, khóa dòng khi sửa, nạp kèm thành viên). */
@Repository
public interface CouncilRepository extends JpaRepository<Council, String> {

    boolean existsByCode(String code);

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Council c WHERE c.id=:id")
    Optional<Council> lockById(@Param("id") String id);

    boolean existsByInnovationRound_IdAndReviewCouncilLevelEnum(
            String roundId, fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level);

    boolean existsByInnovationRound_IdAndDepartment_IdAndReviewCouncilLevelEnum(
            String roundId, String departmentId, ReviewCouncilLevelEnum level);

    @Query(
            "SELECT DISTINCT c FROM Council c LEFT JOIN FETCH c.councilMembers m LEFT JOIN FETCH m.user WHERE c.id IN :ids")
    List<Council> findWithMembersByIds(@Param("ids") java.util.Collection<String> ids);

    Optional<Council> findByCode(String code);

    List<Council> findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum reviewCouncilLevelEnum);

    List<Council> findByReviewCouncilLevelEnumAndDepartment_Id(
            ReviewCouncilLevelEnum reviewCouncilLevelEnum, String departmentId);

    List<Council> findByDepartment_Id(String departmentId);

    List<Council> findByInnovationRound_Id(String roundId);

    List<Council> findByInnovationRound_IdAndStatusIn(
            String roundId,
            java.util.Collection<fit.iuh.innovation.entity.enums.CouncilStatus> statuses);

    @EntityGraph(
            attributePaths = {
                "department",
                "innovationRound",
                "councilMembers",
                "councilMembers.user"
            })
    @Query("SELECT c FROM Council c WHERE c.id = :id")
    Optional<Council> findDetailById(@Param("id") String id);

    @Query(
            "SELECT DISTINCT c FROM Council c JOIN c.councilMembers m WHERE m.user.id=:userId AND (:roundId IS NULL OR c.innovationRound.id=:roundId) AND (:level IS NULL OR c.reviewCouncilLevelEnum=:level) ORDER BY c.createdAt DESC NULLS LAST")
    Page<Council> findOwnFiltered(
            @Param("userId") String userId,
            @Param("roundId") String roundId,
            @Param("level") ReviewCouncilLevelEnum level,
            Pageable pageable);

    /** Hội đồng của tôi có tìm theo tên/mã và lọc trạng thái (null = mọi trạng thái). */
    @Query(
            "SELECT DISTINCT c FROM Council c JOIN c.councilMembers m WHERE m.user.id=:userId AND (:roundId IS NULL OR c.innovationRound.id=:roundId) AND (:level IS NULL OR c.reviewCouncilLevelEnum=:level)"
                    + " AND (:keyword IS NULL OR LOWER(c.name) LIKE LOWER(CONCAT('%',CAST(:keyword AS string),'%')) OR LOWER(COALESCE(c.code,'')) LIKE LOWER(CONCAT('%',CAST(:keyword AS string),'%')))"
                    + " AND (:status IS NULL OR c.status=:status) ORDER BY c.createdAt DESC NULLS LAST")
    Page<Council> searchOwn(
            @Param("userId") String userId,
            @Param("roundId") String roundId,
            @Param("level") ReviewCouncilLevelEnum level,
            @Param("keyword") String keyword,
            @Param("status") fit.iuh.innovation.entity.enums.CouncilStatus status,
            Pageable pageable);

    @Query(
            """
           SELECT DISTINCT c FROM Council c
           JOIN c.councilMembers cm
           WHERE cm.user.id = :userId
           ORDER BY c.createdAt DESC NULLS LAST
           """)
    Page<Council> findCouncilsByUserId(@Param("userId") String userId, Pageable pageable);

    @Query(
            value =
                    """
           SELECT c.* FROM councils c
           LEFT JOIN departments d ON d.department_id = c.department_id
           LEFT JOIN innovation_rounds r ON r.id = c.round_id
           WHERE (:keyword IS NULL OR :keyword = ''
                  OR c.name ILIKE CONCAT('%', :keyword, '%')
                  OR c.code ILIKE CONCAT('%', :keyword, '%')
                  OR COALESCE(d.department_name, '') ILIKE CONCAT('%', :keyword, '%'))
             AND (:level IS NULL OR :level = '' OR c.review_council_level = :level)
             AND (:departmentId IS NULL OR :departmentId = '' OR c.department_id = :departmentId)
             AND (:roundId IS NULL OR :roundId = '' OR c.round_id = :roundId)
             AND (:status IS NULL OR :status = '' OR c.status = :status)
             AND (:active IS NULL
                  OR (:active = true AND (c.finish_at IS NULL OR c.finish_at > NOW()))
                  OR (:active = false AND c.finish_at IS NOT NULL AND c.finish_at <= NOW()))
             AND (:viewerIsGlobal = true
                  OR (:viewerDepartmentId IS NOT NULL AND :viewerDepartmentId <> '' AND c.department_id = :viewerDepartmentId)
                  OR EXISTS (SELECT 1 FROM council_member cm
                             WHERE cm.council_id = c.council_id AND cm.user_id = :viewerId))
           ORDER BY c.created_at DESC NULLS LAST
           """,
            countQuery =
                    """
           SELECT COUNT(*) FROM councils c
           LEFT JOIN departments d ON d.department_id = c.department_id
           LEFT JOIN innovation_rounds r ON r.id = c.round_id
           WHERE (:keyword IS NULL OR :keyword = ''
                  OR c.name ILIKE CONCAT('%', :keyword, '%')
                  OR c.code ILIKE CONCAT('%', :keyword, '%')
                  OR COALESCE(d.department_name, '') ILIKE CONCAT('%', :keyword, '%'))
             AND (:level IS NULL OR :level = '' OR c.review_council_level = :level)
             AND (:departmentId IS NULL OR :departmentId = '' OR c.department_id = :departmentId)
             AND (:roundId IS NULL OR :roundId = '' OR c.round_id = :roundId)
             AND (:status IS NULL OR :status = '' OR c.status = :status)
             AND (:active IS NULL
                  OR (:active = true AND (c.finish_at IS NULL OR c.finish_at > NOW()))
                  OR (:active = false AND c.finish_at IS NOT NULL AND c.finish_at <= NOW()))
             AND (:viewerIsGlobal = true
                  OR (:viewerDepartmentId IS NOT NULL AND :viewerDepartmentId <> '' AND c.department_id = :viewerDepartmentId)
                  OR EXISTS (SELECT 1 FROM council_member cm
                             WHERE cm.council_id = c.council_id AND cm.user_id = :viewerId))
           """,
            nativeQuery = true)
    Page<Council> searchCouncils(
            @Param("keyword") String keyword,
            @Param("level") String level,
            @Param("departmentId") String departmentId,
            @Param("roundId") String roundId,
            @Param("status") String status,
            @Param("active") Boolean active,
            @Param("viewerId") String viewerId,
            @Param("viewerDepartmentId") String viewerDepartmentId,
            @Param("viewerIsGlobal") boolean viewerIsGlobal,
            Pageable pageable);

    /**
     * Escape ký tự đặc biệt của ILIKE (%, _, \) để người dùng không thể dùng làm wildcard. Nên gọi
     * trước khi truyền keyword vào searchCouncils.
     */
    static String escapeLike(String keyword) {
        if (keyword == null) {
            return null;
        }
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
