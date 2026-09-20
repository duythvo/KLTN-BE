package fit.iuh.repository.innovation;

import fit.iuh.entity.Innovation;
import fit.iuh.entity.User;
import fit.iuh.entity.enums.InnovationStatus;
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
}
