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
    List<CouncilInnovation> findByCouncil_Id(String councilId);

    Page<CouncilInnovation> findByCouncil_Id(String councilId, Pageable pageable);

    @Query("""
           SELECT ci FROM CouncilInnovation ci
           JOIN FETCH ci.innovation i
           LEFT JOIN FETCH i.user u
           LEFT JOIN FETCH u.department d
           WHERE ci.council.id = :councilId
             AND (:keyword IS NULL OR :keyword = '' OR i.innovationName ILIKE CONCAT('%', :keyword, '%'))
           """)
    Page<CouncilInnovation> searchByCouncilId(@Param("councilId") String councilId,
                                              @Param("keyword") String keyword,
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

    long countByCouncil_Id(String councilId);

    @Query("""
           SELECT ci FROM CouncilInnovation ci
           JOIN FETCH ci.innovation i
           LEFT JOIN FETCH i.user u
           LEFT JOIN FETCH i.innovationRound r
           WHERE ci.council.id = :councilId
           """)
    List<CouncilInnovation> findWithDetailsByCouncilId(@Param("councilId") String councilId);
}
