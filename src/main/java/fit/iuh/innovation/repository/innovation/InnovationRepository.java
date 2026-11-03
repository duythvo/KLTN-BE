package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.shared.entity.User;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InnovationRepository extends JpaRepository<Innovation, String> {
    Page<Innovation> findByUser(User currentUser, Pageable pageable);

    Page<Innovation> findByIsScoreTrue(Pageable pageable);

    Page<Innovation> findByIsScoreTrueAndStatusIn(Pageable pageable, List<InnovationStatus> statuses);

        @Query(value = """
                        select i.*
                        from innovations i
                        where i.user_id = :userId
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                        order by i.created_at desc
                        """,
                        countQuery = """
                        select count(*)
                        from innovations i
                        where i.user_id = :userId
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                        """,
                        nativeQuery = true)
        Page<Innovation> searchMyInnovations(@Param("userId") String userId,
                                                                                 @Param("status") String status,
                                                                                 @Param("keyword") String keyword,
                                                                                 Pageable pageable);

                        @Query(value = """
                            select i.*
                            from innovations i
                            where i.is_score = true
                              and (:keyword is null or :keyword = ''
                               or i.innovation_name ilike concat('%', :keyword, '%')
                               or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            order by i.created_at desc
                            """,
                            countQuery = """
                            select count(*)
                            from innovations i
                            where i.is_score = true
                              and (:keyword is null or :keyword = ''
                               or i.innovation_name ilike concat('%', :keyword, '%')
                               or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%'))
                            """,
                            nativeQuery = true)
                        Page<Innovation> searchScoredInnovations(@Param("keyword") String keyword, Pageable pageable);

        @Query(value = """
                        SELECT status, COUNT(*) as cnt
                        FROM innovations
                        GROUP BY status
                        """, nativeQuery = true)
        List<Object[]> countByStatusGroup();

        @Query(value = """
                        SELECT TO_CHAR(created_at, 'YYYY-MM') as month, COUNT(*) as cnt
                        FROM innovations
                        WHERE created_at >= (DATE_TRUNC('month', CURRENT_DATE) - INTERVAL '5 months')
                        GROUP BY TO_CHAR(created_at, 'YYYY-MM')
                        ORDER BY month
                        """, nativeQuery = true)
        List<Object[]> countNewPerMonth();

        @Query(value = """
                        select i.*
                        from innovations i
                        join users u on i.user_id = u.user_id
                        where u.department_id = :departmentId
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        order by i.created_at desc
                        """,
                        countQuery = """
                        select count(*)
                        from innovations i
                        join users u on i.user_id = u.user_id
                        where u.department_id = :departmentId
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        """,
                        nativeQuery = true)
        Page<Innovation> searchDepartmentInnovations(@Param("departmentId") String departmentId,
                                                    @Param("roundId") String roundId,
                                                    @Param("status") String status,
                                                    @Param("keyword") String keyword,
                                                    Pageable pageable);

        @Query(value = """
                        select i.*
                        from innovations i
                        left join users u on i.user_id = u.user_id
                        where (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        order by i.created_at desc
                        """,
                        countQuery = """
                        select count(*)
                        from innovations i
                        left join users u on i.user_id = u.user_id
                        where (:departmentId is null or :departmentId = '' or u.department_id = :departmentId)
                            and (:roundId is null or :roundId = '' or i.innovation_round_id = :roundId)
                            and (:status is null or :status = '' or i.status = cast(:status as varchar))
                            and (:keyword is null or :keyword = ''
                             or i.innovation_name ilike concat('%', :keyword, '%')
                             or coalesce(i.basic_text, '') ilike concat('%', :keyword, '%')
                             or u.full_name ilike concat('%', :keyword, '%'))
                        """,
                        nativeQuery = true)
        Page<Innovation> searchAllInnovations(@Param("departmentId") String departmentId,
                                             @Param("roundId") String roundId,
                                             @Param("status") String status,
                                             @Param("keyword") String keyword,
                                             Pageable pageable);
}
