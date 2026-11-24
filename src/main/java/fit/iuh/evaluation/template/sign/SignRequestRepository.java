package fit.iuh.evaluation.template.sign;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SignRequestRepository extends JpaRepository<SignRequest, String> {
    List<SignRequest> findByCreatedByOrderByCreatedAtDesc(String createdBy);

    /** Văn bản có ô ký giao cho người này (đang chờ hoặc đã ký). */
    @Query("select distinct r from SignRequest r join r.steps s where s.assigneeId = :userId order by r.createdAt desc")
    List<SignRequest> findAssignedTo(@org.springframework.data.repository.query.Param("userId") String userId);

    List<SignRequest> findAllByOrderByCreatedAtDesc();
}
