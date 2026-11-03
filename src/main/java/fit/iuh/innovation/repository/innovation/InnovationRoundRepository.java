package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.InnovationRound;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InnovationRoundRepository extends JpaRepository<InnovationRound, String> {
		@Query(value = """
						select exists(
							select 1
							from innovation_rounds ir
							where ir.start_date is not null
							  and ir.end_date is not null
							  and ir.start_date <= now()
							  and ir.end_date >= now()
							  and ir.innovation_round_status in ('ACTIVE', 'OPEN')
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
							and (:active is null or (:active = true and ir.innovation_round_status in ('ACTIVE', 'OPEN')) or (:active = false and ir.innovation_round_status not in ('ACTIVE', 'OPEN')))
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
							and (:active is null or (:active = true and ir.innovation_round_status in ('ACTIVE', 'OPEN')) or (:active = false and ir.innovation_round_status not in ('ACTIVE', 'OPEN')))
						""",
						nativeQuery = true)
		Page<InnovationRound> searchInnovationRounds(@Param("keyword") String keyword,
																								 @Param("status") String status,
																 @Param("year") String year,
																 @Param("active") Boolean active,
																								 Pageable pageable);
}
