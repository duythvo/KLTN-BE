package fit.iuh.evaluation.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AuditLogService {

    void logAction(String actorId, String actorRole, String actionType,
                   String targetEntityType, String targetEntityId,
                   String ipAddress, String userAgent, String detailsJson);

    void logSensitivePiiAccess(String actorId, String targetUserId, String formCode, String ipAddress);

    Page<AuditLog> getAuditLogs(String actionType, String actorId, String status, Pageable pageable);
}
