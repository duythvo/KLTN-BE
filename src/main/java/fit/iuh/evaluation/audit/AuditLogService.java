package fit.iuh.evaluation.audit;

public interface AuditLogService {

    void logAction(String actorId, String actorRole, String actionType,
                   String targetEntityType, String targetEntityId,
                   String ipAddress, String userAgent, String detailsJson);

    void logSensitivePiiAccess(String actorId, String targetUserId, String formCode, String ipAddress);
}

