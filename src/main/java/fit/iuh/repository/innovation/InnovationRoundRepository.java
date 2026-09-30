package fit.iuh.repository.innovation;

import fit.iuh.dto.response.InnovationRoundResponse;
import fit.iuh.entity.InnovationRound;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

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

		/**
		 * Trang danh sách đợt sáng kiến trong 1 câu JPQL duy nhất
		 * (gộp đếm Phase + Criteria bằng aggregate — hết N+1).
		 * Giữ nguyên ngữ filter của native query cũ: keyword ILIKE trên
		 * name/acedamicYear/description, year khớp một phần, status so sánh enum.
		 */
		@Query(value = """
						SELECT new fit.iuh.dto.response.InnovationRoundResponse(
							ir.id,
							ir.name,
							ir.acedamicYear,
							ir.startDate,
							ir.endDate,
							CAST(COUNT(DISTINCT ip.id) AS integer),
							CAST(COUNT(DISTINCT sc.id) AS integer),
							ir.innovationRoundStatus
						)
						FROM InnovationRound ir
						LEFT JOIN ir.innovationPhases ip
						LEFT JOIN ir.innovationDecision idec
						LEFT JOIN idec.scoringCriteria sc
						WHERE (:keyword IS NULL OR :keyword = ''
								OR LOWER(ir.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
								OR LOWER(ir.acedamicYear) LIKE LOWER(CONCAT('%', :keyword, '%'))
								OR LOWER(ir.description) LIKE LOWER(CONCAT('%', :keyword, '%')))
						  AND (:status IS NULL OR :status = ''
								OR CAST(ir.innovationRoundStatus AS string) = :status)
						  AND (:year IS NULL OR :year = ''
								OR LOWER(ir.acedamicYear) LIKE LOWER(CONCAT('%', :year, '%')))
						  AND (:active IS NULL
								OR (:active = true AND ir.innovationRoundStatus IN (
									fit.iuh.entity.enums.InnovationRoundStatus.ACTIVE,
									fit.iuh.entity.enums.InnovationRoundStatus.OPEN))
								OR (:active = false AND ir.innovationRoundStatus NOT IN (
									fit.iuh.entity.enums.InnovationRoundStatus.ACTIVE,
									fit.iuh.entity.enums.InnovationRoundStatus.OPEN)))
						GROUP BY ir.id, ir.name, ir.acedamicYear, ir.startDate, ir.endDate,
								 ir.description, ir.innovationRoundStatus, ir.createdAt
						ORDER BY ir.createdAt DESC
						""",
						countQuery = """
						SELECT COUNT(ir.id)
						FROM InnovationRound ir
						WHERE (:keyword IS NULL OR :keyword = ''
								OR LOWER(ir.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
								OR LOWER(ir.acedamicYear) LIKE LOWER(CONCAT('%', :keyword, '%'))
								OR LOWER(ir.description) LIKE LOWER(CONCAT('%', :keyword, '%')))
						  AND (:status IS NULL OR :status = ''
								OR CAST(ir.innovationRoundStatus AS string) = :status)
						  AND (:year IS NULL OR :year = ''
								OR LOWER(ir.acedamicYear) LIKE LOWER(CONCAT('%', :year, '%')))
						  AND (:active IS NULL
								OR (:active = true AND ir.innovationRoundStatus IN (
									fit.iuh.entity.enums.InnovationRoundStatus.ACTIVE,
									fit.iuh.entity.enums.InnovationRoundStatus.OPEN))
								OR (:active = false AND ir.innovationRoundStatus NOT IN (
									fit.iuh.entity.enums.InnovationRoundStatus.ACTIVE,
									fit.iuh.entity.enums.InnovationRoundStatus.OPEN)))
						""")
		Page<InnovationRoundResponse> searchInnovationRounds(@Param("keyword") String keyword,
															 @Param("status") String status,
															 @Param("year") String year,
															 @Param("active") Boolean active,
															 Pageable pageable);
}
