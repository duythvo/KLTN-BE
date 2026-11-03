package fit.iuh.innovation.repository.council;

import fit.iuh.innovation.entity.ReviewScore;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReviewScoreRepository extends JpaRepository<ReviewScore, String> {
    List<ReviewScore> findByCouncilMember_Council_Id(String councilId);

    List<ReviewScore> findByInnovation_Id(String innovationId);

    Page<ReviewScore> findByCouncilMember_Council_Id(String councilId, Pageable pageable);

    boolean existsByCouncilMember_IdAndInnovation_Id(String councilMemberId, String innovationId);

    void deleteByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    boolean existsByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    boolean existsByCouncilMember_Id(String councilMemberId);

    long countByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);

    List<ReviewScore> findByCouncilMember_Council_IdAndInnovation_Id(String councilId, String innovationId);
}