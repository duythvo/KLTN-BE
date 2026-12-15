package fit.iuh.innovation.repository.council;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;

import fit.iuh.innovation.entity.CouncilInnovation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CouncilInnovationRepository extends JpaRepository<CouncilInnovation, String> {
    @Query("SELECT ci FROM CouncilInnovation ci JOIN FETCH ci.council WHERE ci.innovation.id IN :ids AND ci.council.reviewCouncilLevelEnum=fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA")
    List<CouncilInnovation> findFacultyForIdeas(@Param("ids") java.util.Collection<String> ids);
    @Query("""
        SELECT DISTINCT ci FROM CouncilInnovation ci JOIN FETCH ci.innovation i JOIN FETCH i.user u
        LEFT JOIN FETCH i.coInnovation co LEFT JOIN FETCH co.user JOIN FETCH ci.council c
        WHERE i.isScore=true AND i.status=fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_KHOA_REVIEW
          AND c.reviewCouncilLevelEnum=fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
          AND c.status<>fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED
          AND (:roundId IS NULL OR i.innovationRound.id=:roundId)
          AND (:departmentId IS NULL OR u.department.id=:departmentId) AND (:owner IS NULL OR u.id=:owner)
        """)
    List<CouncilInnovation> findPendingForDashboard(@Param("roundId") String roundId,@Param("departmentId") String departmentId,@Param("owner") String owner);
    @Query("""
            SELECT DISTINCT ci FROM CouncilInnovation ci JOIN FETCH ci.innovation i
            LEFT JOIN FETCH i.user LEFT JOIN FETCH i.coInnovation co LEFT JOIN FETCH co.user
            WHERE ci.council.id IN :ids
            """)
    List<CouncilInnovation> findForProgress(@Param("ids") java.util.Collection<String> ids);

    @Query("""
            SELECT COUNT(ci) > 0 FROM CouncilInnovation ci
            WHERE ci.innovation.id = :innovationId
              AND ci.council.reviewCouncilLevelEnum = fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
              AND ci.council.status = fit.iuh.innovation.entity.enums.CouncilStatus.COMPLETED
              AND ci.council.innovationRound = ci.innovation.innovationRound
            """)
    boolean hasCompletedFacultyReview(@Param("innovationId") String innovationId);

    List<CouncilInnovation> findByCouncil_Id(String councilId);

    Page<CouncilInnovation> findByCouncil_Id(String councilId, Pageable pageable);

    @Query("""
           SELECT ci FROM CouncilInnovation ci
           JOIN FETCH ci.innovation i
           LEFT JOIN FETCH i.user u
           LEFT JOIN FETCH u.department d
           WHERE ci.council.id = :councilId
             AND (:keyword IS NULL OR :keyword = '' OR i.innovationName ILIKE CONCAT('%', :keyword, '%'))
             AND i.status IN :statuses
           """)
    Page<CouncilInnovation> searchByCouncilId(@Param("councilId") String councilId,
                                              @Param("keyword") String keyword,
                                              @Param("statuses") java.util.Collection<fit.iuh.innovation.entity.enums.InnovationStatus> statuses,
                                              Pageable pageable);

    boolean existsByCouncil_IdAndInnovation_Id(String councilId, String innovationId);

    /**
     * Kiểm tra sáng kiến đã bị phân công vào một hội đồng KHÁC cùng cấp và cùng đợt.
     * roundId = null nghĩa là hội đồng hiện tại không gắn đợt → chỉ so sánh theo cấp.
     * Hội đồng CANCELLED (đã hủy) không chặn phân công lại.
     */
    @Query("""
           SELECT COUNT(ci) > 0 FROM CouncilInnovation ci
           WHERE ci.innovation.id = :innovationId
             AND ci.council.id <> :excludeCouncilId
             AND ci.council.reviewCouncilLevelEnum = :level
             AND ci.council.status <> fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED
             AND (:roundId IS NULL OR ci.council.innovationRound.id = :roundId)
           """)
    boolean existsElsewhere(@Param("innovationId") String innovationId,
                            @Param("level") fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level,
                            @Param("roundId") String roundId,
                            @Param("excludeCouncilId") String excludeCouncilId);

    Optional<CouncilInnovation> findByCouncil_IdAndInnovation_Id(String councilId, String innovationId);

    void deleteByCouncil_IdAndInnovation_Id(String councilId, String innovationId);

    void deleteByInnovation_Id(String innovationId);

    boolean existsByInnovation_Id(String innovationId);

    long countByCouncil_Id(String councilId);
    List<CouncilInnovation> findByInnovation_Id(String innovationId);
    @Query("SELECT COUNT(ci)>0 FROM CouncilInnovation ci JOIN ci.council.councilMembers m WHERE ci.innovation.id=:innovationId AND m.user.id=:userId")
    boolean hasReader(@Param("innovationId") String innovationId,@Param("userId") String userId);

    @Query("""
           SELECT ci FROM CouncilInnovation ci
           JOIN FETCH ci.innovation i
           LEFT JOIN FETCH i.user u
           LEFT JOIN FETCH i.innovationRound r
           WHERE ci.council.id = :councilId
           """)
    List<CouncilInnovation> findWithDetailsByCouncilId(@Param("councilId") String councilId);
}
