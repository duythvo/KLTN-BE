package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.entity.User;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Truy vấn sáng kiến: danh sách theo vai trò / tab, tìm kiếm, đếm cho thống kê. */
@Repository
public interface InnovationRepository extends JpaRepository<Innovation, String> {
    boolean existsByInnovationRound_IdAndIsScoreTrueAndStatusNotIn(
            String roundId, List<InnovationStatus> statuses);

    @Query(
            """
        SELECT i FROM Innovation i JOIN i.user u WHERE i.isScore=true AND i.status IN :statuses
          AND (:roundId IS NULL OR i.innovationRound.id=:roundId)
          AND (:departmentId IS NULL OR u.department.id=:departmentId) AND (:owner IS NULL OR u.id=:owner OR (i.status<>fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT AND EXISTS (SELECT 1 FROM CoInnovation c WHERE c.innovation=i AND c.user.id=:owner)))
          AND (:keyword IS NULL OR LOWER(i.innovationName) LIKE LOWER(CONCAT('%',CAST(:keyword AS string),'%'))
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%',CAST(:keyword AS string),'%')))
        ORDER BY i.createdAt DESC,i.id
        """)
    Page<Innovation> dashboardRecords(
            @Param("roundId") String roundId,
            @Param("departmentId") String departmentId,
            @Param("owner") String owner,
            @Param("statuses") List<InnovationStatus> statuses,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query(
            """
        SELECT d.id,d.departmentName,i.status,i.isScore,COUNT(i) FROM Innovation i
        JOIN i.user u LEFT JOIN u.department d
        WHERE (:roundId IS NULL OR i.innovationRound.id=:roundId)
          AND (:departmentId IS NULL OR d.id=:departmentId) AND (:owner IS NULL OR u.id=:owner OR (i.status<>fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT AND EXISTS (SELECT 1 FROM CoInnovation c WHERE c.innovation=i AND c.user.id=:owner)))
        GROUP BY d.id,d.departmentName,i.status,i.isScore
        """)
    List<Object[]> dashboardCounts(
            @Param("roundId") String roundId,
            @Param("departmentId") String departmentId,
            @Param("owner") String owner);

    @Query(
            """
        SELECT i.createdAt FROM Innovation i JOIN i.user u LEFT JOIN u.department d
        WHERE i.createdAt>=:since AND i.status<>fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT
          AND (:roundId IS NULL OR i.innovationRound.id=:roundId)
          AND (:departmentId IS NULL OR d.id=:departmentId) AND (:owner IS NULL OR u.id=:owner OR (i.status<>fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT AND EXISTS (SELECT 1 FROM CoInnovation c WHERE c.innovation=i AND c.user.id=:owner)))
        """)
    List<java.util.Date> dashboardCreatedSince(
            @Param("since") java.util.Date since,
            @Param("roundId") String roundId,
            @Param("departmentId") String departmentId,
            @Param("owner") String owner);

    @Query(
            """
        SELECT i FROM Innovation i WHERE i.innovationRound.id=:roundId AND i.isScore=true
          AND (i.status=fit.iuh.innovation.entity.enums.InnovationStatus.KHOA_APPROVED
            OR (i.status=fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_TRUONG_REVIEW
              AND NOT EXISTS (SELECT o.id FROM CouncilInnovation o WHERE o.innovation=i AND o.council.innovationRound=i.innovationRound
                AND o.council.reviewCouncilLevelEnum=fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG
                AND o.council.status<>fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED)))
          AND EXISTS (SELECT ci.id FROM CouncilInnovation ci WHERE ci.innovation=i
            AND ci.council.innovationRound=i.innovationRound
            AND ci.council.reviewCouncilLevelEnum=fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
            AND ci.council.status=fit.iuh.innovation.entity.enums.CouncilStatus.COMPLETED)
        """)
    List<Innovation> findReadyForSchool(@Param("roundId") String roundId);

    @Query(
            """
            SELECT i FROM Innovation i JOIN i.user u
            WHERE i.isScore = true AND i.status IN (fit.iuh.innovation.entity.enums.InnovationStatus.KHOA_APPROVED, fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_TRUONG_REVIEW)
              AND (:roundId IS NULL OR i.innovationRound.id = :roundId)
              AND (:departmentId IS NULL OR u.department.id = :departmentId)
              AND (:keyword IS NULL OR :keyword = '' OR LOWER(i.innovationName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
              AND EXISTS (SELECT ci.id FROM CouncilInnovation ci WHERE ci.innovation = i
                AND ci.council.innovationRound = i.innovationRound
                AND ci.council.reviewCouncilLevelEnum = fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
                AND ci.council.status = fit.iuh.innovation.entity.enums.CouncilStatus.COMPLETED)
            ORDER BY i.createdAt DESC, i.id
            """)
    Page<Innovation> findSchoolPending(
            @Param("roundId") String roundId,
            @Param("departmentId") String departmentId,
            @Param("keyword") String keyword,
            Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Innovation i WHERE i.id = :id")
    java.util.Optional<Innovation> findForSchoolDecision(@Param("id") String id);

    @Query(
            """
            SELECT i FROM Innovation i JOIN FETCH i.user u
            WHERE i.innovationRound.id = :roundId AND u.department.id = :departmentId
              AND (i.status = fit.iuh.innovation.entity.enums.InnovationStatus.SUBMITTED
                OR (i.status = fit.iuh.innovation.entity.enums.InnovationStatus.PENDING_KHOA_REVIEW
                  AND NOT EXISTS (SELECT o.id FROM CouncilInnovation o WHERE o.innovation = i AND o.council.innovationRound = i.innovationRound
                    AND o.council.reviewCouncilLevelEnum = fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA
                    AND o.council.status <> fit.iuh.innovation.entity.enums.CouncilStatus.CANCELLED)))
            ORDER BY i.createdAt, i.id
            """)
    List<Innovation> findSubmittedForCouncil(
            @Param("roundId") String roundId, @Param("departmentId") String departmentId);

    Page<Innovation> findByUser(User currentUser, Pageable pageable);

    Page<Innovation> findByIsScoreTrue(Pageable pageable);

    Page<Innovation> findByIsScoreTrueAndStatusIn(
            Pageable pageable, List<InnovationStatus> statuses);

    @Query(
            value =
                    """
                        select i.*
                        from innovations i
                        where (i.user_id = :userId
                             or (i.status <> 'DRAFT' and exists (select 1 from co_innovation c where c.innovation_id = i.id and c.user_id = :userId)))
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = cast(:roundId as varchar))
                            and (:scoreType is null or :scoreType = '' or (cast(:scoreType as varchar) = 'SCORE' and i.is_score)
                             or (cast(:scoreType as varchar) = 'NO_SCORE' and not i.is_score))
                        order by i.created_at desc
                        """,
            countQuery =
                    """
                        select count(*)
                        from innovations i
                        where (i.user_id = :userId
                             or (i.status <> 'DRAFT' and exists (select 1 from co_innovation c where c.innovation_id = i.id and c.user_id = :userId)))
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = cast(:roundId as varchar))
                            and (:scoreType is null or :scoreType = '' or (cast(:scoreType as varchar) = 'SCORE' and i.is_score)
                             or (cast(:scoreType as varchar) = 'NO_SCORE' and not i.is_score))
                        """,
            nativeQuery = true)
    Page<Innovation> searchMyInnovations(
            @Param("userId") String userId,
            @Param("roundId") String roundId,
            @Param("scoreType") String scoreType,
            @Param("status") String status,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query(
            value =
                    """
                            select i.*
                            from innovations i
                            where i.is_score = true
                              and (:keyword is null or :keyword = ''
                               or i.innovation_name ilike concat('%', :keyword, '%')
                               or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            order by i.created_at desc
                            """,
            countQuery =
                    """
                            select count(*)
                            from innovations i
                            where i.is_score = true
                              and (:keyword is null or :keyword = ''
                               or i.innovation_name ilike concat('%', :keyword, '%')
                               or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            """,
            nativeQuery = true)
    Page<Innovation> searchScoredInnovations(@Param("keyword") String keyword, Pageable pageable);

    @Query(
            value =
                    """
                        SELECT status, COUNT(*) as cnt
                        FROM innovations
                        GROUP BY status
                        """,
            nativeQuery = true)
    List<Object[]> countByStatusGroup();

    @Query(
            value =
                    """
                        SELECT TO_CHAR(created_at, 'YYYY-MM') as month, COUNT(*) as cnt
                        FROM innovations
                        WHERE created_at >= (DATE_TRUNC('month', CURRENT_DATE) - INTERVAL '5 months')
                        GROUP BY TO_CHAR(created_at, 'YYYY-MM')
                        ORDER BY month
                        """,
            nativeQuery = true)
    List<Object[]> countNewPerMonth();

    @Query(
            value =
                    """
                        select i.*
                        from innovations i
                        join users u on i.user_id = u.user_id
                        where u.department_id = :departmentId
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and i.status <> 'DRAFT'
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        order by i.created_at desc
                        """,
            countQuery =
                    """
                        select count(*)
                        from innovations i
                        join users u on i.user_id = u.user_id
                        where u.department_id = :departmentId
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and i.status <> 'DRAFT'
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        """,
            nativeQuery = true)
    Page<Innovation> searchDepartmentInnovations(
            @Param("departmentId") String departmentId,
            @Param("roundId") String roundId,
            @Param("status") String status,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query(
            value =
                    """
                        select i.*
                        from innovations i
                        left join users u on i.user_id = u.user_id
                        where (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and i.status <> 'DRAFT'
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        order by i.created_at desc
                        """,
            countQuery =
                    """
                        select count(*)
                        from innovations i
                        left join users u on i.user_id = u.user_id
                        where (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = any(string_to_array(cast(:status as varchar), ',')))
                            and i.status <> 'DRAFT'
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        """,
            nativeQuery = true)
    Page<Innovation> searchAllInnovations(
            @Param("departmentId") String departmentId,
            @Param("roundId") String roundId,
            @Param("status") String status,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query("SELECT i.id FROM Innovation i WHERE i.innovationRound.id = :roundId")
    List<String> findIdsByRoundId(@Param("roundId") String roundId);

    boolean existsByInnovationRound_IdAndIsScoreTrueAndStatusIn(
            String roundId, java.util.Collection<InnovationStatus> statuses);

    /**
     * Trường đã duyệt (hoặc Khoa duyệt bài không chấm điểm), chưa có quyết định công bố — QLKH chọn
     * để công bố.
     */
    @Query(
            """
        SELECT i FROM Innovation i JOIN FETCH i.innovationRound r LEFT JOIN FETCH i.user u LEFT JOIN FETCH u.department
        WHERE (i.status=fit.iuh.innovation.entity.enums.InnovationStatus.TRUONG_APPROVED
               OR (i.isScore=false AND i.status=fit.iuh.innovation.entity.enums.InnovationStatus.KHOA_APPROVED))
          AND i.recognitionDecision IS NULL
          AND (:roundId IS NULL OR r.id = :roundId)
        ORDER BY r.startDate DESC, i.innovationName
        """)
    List<Innovation> findPendingRecognition(@Param("roundId") String roundId);

    @Query(
            """
        SELECT i FROM Innovation i LEFT JOIN FETCH i.user u LEFT JOIN FETCH u.department
        WHERE i.recognitionDecision.id IN :ids ORDER BY i.innovationName
        """)
    List<Innovation> findByRecognitionDecisionIds(@Param("ids") java.util.Collection<String> ids);

    /**
     * Một tab của danh sách cấp Khoa / Trường: các trạng thái cho trước, có chấm điểm hoặc chỉ theo
     * dõi, lọc tùy chọn theo khoa / đợt / từ khóa.
     */
    @Query(
            """
        SELECT i FROM Innovation i JOIN i.user u LEFT JOIN u.department d
        WHERE i.status IN :statuses AND i.isScore = :scored
          AND (:departmentId IS NULL OR d.id = :departmentId)
          AND (:roundId IS NULL OR i.innovationRound.id = :roundId)
          AND (:keyword IS NULL OR LOWER(i.innovationName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%'))
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS string), '%')))
        ORDER BY i.createdAt DESC, i.id
        """)
    Page<Innovation> searchByStage(
            @Param("statuses") java.util.Collection<InnovationStatus> statuses,
            @Param("scored") boolean scored,
            @Param("departmentId") String departmentId,
            @Param("roundId") String roundId,
            @Param("keyword") String keyword,
            Pageable pageable);

    /**
     * Có sáng kiến của tác giả chính (theo id hoặc mã nhân sự) đạt trạng thái cho trước, thuộc đợt
     * sáng kiến của năm học cho trước.
     */
    @Query(
            """
        SELECT COUNT(i) > 0 FROM Innovation i JOIN i.user u JOIN i.innovationRound r
        WHERE (u.id = :userId OR LOWER(u.personalId) = LOWER(:userId))
          AND TRIM(r.acedamicYear) = :academicYear
          AND i.status IN :statuses
        """)
    boolean existsByAuthorAndAcademicYear(
            @Param("userId") String userId,
            @Param("academicYear") String academicYear,
            @Param("statuses") java.util.Collection<InnovationStatus> statuses);

    /**
     * Sáng kiến đạt trạng thái cho trước trong đợt của năm học, mà cá nhân là tác giả chính hoặc
     * đồng tác giả.
     */
    @Query(
            """
        SELECT DISTINCT i FROM Innovation i JOIN i.innovationRound r LEFT JOIN i.user u
        WHERE TRIM(r.acedamicYear) = :academicYear AND i.status IN :statuses
          AND ((u.id = :userId OR LOWER(u.personalId) = LOWER(:userId))
               OR EXISTS (SELECT 1 FROM CoInnovation c JOIN c.user cu
                          WHERE c.innovation = i AND (cu.id = :userId OR LOWER(cu.personalId) = LOWER(:userId))))
        ORDER BY i.innovationName
        """)
    List<Innovation> findApprovedByAuthorOrCoauthor(
            @Param("userId") String userId,
            @Param("academicYear") String academicYear,
            @Param("statuses") java.util.Collection<InnovationStatus> statuses);

    /**
     * Sáng kiến đạt trạng thái cho trước mà một trong các định danh (UUID hoặc mã nhân sự) là tác
     * giả chính hoặc đồng tác giả — mọi năm học (lọc năm học ở service sau khi chuẩn hoá). Lấy kèm
     * đợt, tác giả, đồng tác giả trong cùng truy vấn.
     */
    @Query(
            """
        SELECT DISTINCT i FROM Innovation i JOIN FETCH i.innovationRound r LEFT JOIN FETCH i.user u
        LEFT JOIN FETCH i.coInnovation co LEFT JOIN FETCH co.user
        WHERE i.status IN :statuses
          AND (u.id IN :keys OR LOWER(u.personalId) IN :lowerKeys
               OR EXISTS (SELECT 1 FROM CoInnovation c JOIN c.user cu
                          WHERE c.innovation = i AND (cu.id IN :keys OR LOWER(cu.personalId) IN :lowerKeys)))
        """)
    List<Innovation> findByStatusAndAnyAuthor(
            @Param("keys") java.util.Collection<String> keys,
            @Param("lowerKeys") java.util.Collection<String> lowerKeys,
            @Param("statuses") java.util.Collection<InnovationStatus> statuses);
}
