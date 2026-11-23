package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EvaluationPeriodRepository extends JpaRepository<EvaluationPeriod, String> {
    Optional<EvaluationPeriod> findByAcademicYear(String academicYear);
    boolean existsByAcademicYear(String academicYear);
    boolean existsByAcademicYearAndIdNot(String academicYear, String id);
    List<EvaluationPeriod> findByStatus(PeriodStatus status);
    Optional<EvaluationPeriod> findFirstByStatusOrderByStartDateDesc(PeriodStatus status);

    boolean existsByStatusAndIdNot(PeriodStatus status, String id);

    /** keyword is never null ("" matches everything); an empty status list means every status. */
    @Query("""
            select p from EvaluationPeriod p
            where (:anyStatus = true or p.status in :statuses)
              and (lower(p.academicYear) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(p.name, '')) like lower(concat('%', :keyword, '%')))
            """)
    Page<EvaluationPeriod> search(@Param("anyStatus") boolean anyStatus, @Param("statuses") List<PeriodStatus> statuses,
                                  @Param("keyword") String keyword, Pageable pageable);
}
