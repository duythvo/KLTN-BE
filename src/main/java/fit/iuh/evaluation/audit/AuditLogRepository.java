package fit.iuh.evaluation.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, String> {

    Page<AuditLog> findByActorIdOrderByCreatedAtDesc(String actorId, Pageable pageable);

    Page<AuditLog> findByTargetEntityTypeAndTargetEntityIdOrderByCreatedAtDesc(
            String targetEntityType, String targetEntityId, Pageable pageable);

    Page<AuditLog> findByActionTypeOrderByCreatedAtDesc(String actionType, Pageable pageable);

    @Query("SELECT a FROM AuditLog a WHERE " +
           "(:actionType IS NULL OR :actionType = '' OR a.actionType = :actionType) AND " +
           "(:actorId IS NULL OR :actorId = '' OR LOWER(a.actorId) LIKE LOWER(CONCAT('%', :actorId, '%'))) AND " +
           "(:status IS NULL OR :status = '' OR a.status = :status) " +
           "ORDER BY a.createdAt DESC")
    Page<AuditLog> searchLogs(@Param("actionType") String actionType,
                              @Param("actorId") String actorId,
                              @Param("status") String status,
                              Pageable pageable);
}
