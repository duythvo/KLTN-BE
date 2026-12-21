package fit.iuh.innovation.repository.council;

import fit.iuh.innovation.entity.ReviewScore;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Truy vấn phiếu chấm. */
@Repository
public interface ReviewScoreRepository extends JpaRepository<ReviewScore, String> {
    @org.springframework.data.jpa.repository.Query(
            """
            SELECT s FROM ReviewScore s JOIN FETCH s.councilMember m JOIN FETCH m.council
            JOIN FETCH s.innovation WHERE m.council.id IN :ids
            """)
    List<ReviewScore> findForProgress(
            @org.springframework.data.repository.query.Param("ids")
                    java.util.Collection<String> ids);

    List<ReviewScore> findByCouncilMember_Council_Id(String councilId);

    List<ReviewScore> findByInnovation_Id(String innovationId);

    Page<ReviewScore> findByCouncilMember_Council_Id(String councilId, Pageable pageable);

    boolean existsByCouncilMember_IdAndInnovation_Id(String councilMemberId, String innovationId);

    void deleteByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    boolean existsByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    boolean existsByCouncilMember_Id(String councilMemberId);

    boolean existsByCouncilMember_Council_Id(String councilId);

    long countByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    List<ReviewScore> findByCouncilMember_Council_IdAndInnovation_Id(
            String councilId, String innovationId);
}
