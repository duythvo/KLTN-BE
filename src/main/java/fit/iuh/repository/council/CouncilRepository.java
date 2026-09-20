package fit.iuh.repository.council;

import fit.iuh.entity.Council;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CouncilRepository extends JpaRepository<Council, String> {
	List<Council> findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum reviewCouncilLevelEnum);

	List<Council> findByReviewCouncilLevelEnumAndDepartment_Id(ReviewCouncilLevelEnum reviewCouncilLevelEnum, String departmentId);

	List<Council> findByDepartment_Id(String departmentId);

		@Query(value = """
						select c.*
						from councils c
						left join departments d on d.department_id = c.department_id
						where (:keyword is null or :keyword = ''
							 or c.name ilike concat('%', :keyword, '%')
							 or coalesce(c.review_council_level, '') ilike concat('%', :keyword, '%')
							 or coalesce(d.department_name, '') ilike concat('%', :keyword, '%'))
							and (:level is null or :level = '' or c.review_council_level = cast(:level as varchar))
							and (:departmentId is null or :departmentId = '' or c.department_id = :departmentId)
							and (:active is null
									 or (:active = true and (c.finish_at is null or c.finish_at > now()))
									 or (:active = false and c.finish_at is not null and c.finish_at <= now()))
						order by c.created_at desc
						""",
						countQuery = """
						select count(*)
						from councils c
						left join departments d on d.department_id = c.department_id
						where (:keyword is null or :keyword = ''
							 or c.name ilike concat('%', :keyword, '%')
							 or coalesce(c.review_council_level, '') ilike concat('%', :keyword, '%')
							 or coalesce(d.department_name, '') ilike concat('%', :keyword, '%'))
							and (:level is null or :level = '' or c.review_council_level = cast(:level as varchar))
							and (:departmentId is null or :departmentId = '' or c.department_id = :departmentId)
							and (:active is null
									 or (:active = true and (c.finish_at is null or c.finish_at > now()))
									 or (:active = false and c.finish_at is not null and c.finish_at <= now()))
						""",
						nativeQuery = true)
		Page<Council> searchCouncils(@Param("keyword") String keyword,
																 @Param("level") String level,
																 @Param("departmentId") String departmentId,
																 @Param("active") Boolean active,
																 Pageable pageable);
}
