package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.InnovationRound;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Date;

@Repository
public interface InnovationRoundRepository extends JpaRepository<InnovationRound, String> {
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT r FROM InnovationRound r WHERE r.id = :id")
        java.util.Optional<InnovationRound> findForCouncilCreation(@Param("id") String id);

        @EntityGraph(attributePaths = "innovationPhases")
        @Query("""
                SELECT r FROM InnovationRound r WHERE r.innovationRoundStatus = :status
                  AND r.startDate >= :today AND r.startDate < :nextDay AND r.endDate >= :today
                """)
        List<InnovationRound> findStartingOnDate(@Param("status") InnovationRoundStatus status,
                @Param("today") Date today, @Param("nextDay") Date nextDay);

        @Modifying
        @Query(value = """
                UPDATE innovation_rounds SET innovation_round_status = 'ACTIVE'
                WHERE id = :id AND innovation_round_status = 'DRAFT'
                  AND start_date >= :today AND start_date < :nextDay AND end_date >= :today
                """, nativeQuery = true)
        int activateDraftIfDue(@Param("id") String id, @Param("nextDay") Date nextDay, @Param("today") Date today);

		/** Đợt khác (chưa vô hiệu) trùng tên trong cùng năm học — bỏ qua chính đợt {@code excludeId}. */
		@Query(value = """
						select exists(select 1 from innovation_rounds ir
							where ir.id <> coalesce(:excludeId, '')
							  and ir.innovation_round_status <> 'DISABLED'
							  and lower(trim(ir.name)) = lower(trim(:name))
							  and coalesce(ir.acedamic_year, '') = coalesce(:year, ''))
						""", nativeQuery = true)
		boolean existsSameName(@Param("name") String name, @Param("year") String year, @Param("excludeId") String excludeId);

		/** Đợt khác (chưa vô hiệu) có khoảng thời gian chồng lên [start, end]. */
		@Query(value = """
						select exists(select 1 from innovation_rounds ir
							where ir.id <> coalesce(:excludeId, '')
							  and ir.innovation_round_status <> 'DISABLED'
							  and ir.start_date is not null and ir.end_date is not null
							  and ir.start_date <= :end and ir.end_date >= :start)
						""", nativeQuery = true)
		boolean existsOverlapping(@Param("start") Date start, @Param("end") Date end, @Param("excludeId") String excludeId);

		@Query(value = """
						select exists(
							select 1
							from innovation_rounds ir
							where ir.start_date is not null
							  and ir.end_date is not null
							  and ir.start_date <= now()
							  and ir.end_date >= now()
							  and ir.innovation_round_status = 'ACTIVE'
						)
						""", nativeQuery = true)
		boolean existsActiveInnovationRound();

		@Query(value = """
						select ir.*
						from innovation_rounds ir
						where (:keyword is null or :keyword = ''
							 or ir.name ilike concat('%', :keyword, '%')
							 or coalesce(ir.acedamic_year, '') ilike concat('%', :keyword, '%')
							 or coalesce(ir.description, '') ilike concat('%', :keyword, '%'))
							and (:status is null or :status = '' or ir.innovation_round_status = cast(:status as varchar))
							and (:year is null or :year = '' or coalesce(ir.acedamic_year, '') ilike concat('%', :year, '%'))
							and (:active is null or (:active = true and ir.innovation_round_status = 'ACTIVE') or (:active = false and ir.innovation_round_status <> 'ACTIVE'))
						order by ir.created_at desc
						""",
						countQuery = """
						select count(*)
						from innovation_rounds ir
						where (:keyword is null or :keyword = ''
							 or ir.name ilike concat('%', :keyword, '%')
							 or coalesce(ir.acedamic_year, '') ilike concat('%', :keyword, '%')
							 or coalesce(ir.description, '') ilike concat('%', :keyword, '%'))
							and (:status is null or :status = '' or ir.innovation_round_status = cast(:status as varchar))
							and (:year is null or :year = '' or coalesce(ir.acedamic_year, '') ilike concat('%', :year, '%'))
							and (:active is null or (:active = true and ir.innovation_round_status = 'ACTIVE') or (:active = false and ir.innovation_round_status <> 'ACTIVE'))
						""",
						nativeQuery = true)
		Page<InnovationRound> searchInnovationRounds(@Param("keyword") String keyword,
																								 @Param("status") String status,
																 @Param("year") String year,
																 @Param("active") Boolean active,
																								 Pageable pageable);
}
