package fit.iuh.evaluation.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAction(String actorId, String actorRole, String actionType,
                           String targetEntityType, String targetEntityId,
                           String ipAddress, String userAgent, String detailsJson) {
        try {
            // Chuẩn hóa JSON: nếu null, rỗng hoặc chỉ toàn khoảng trắng thì set null để tránh lỗi Postgres 22P02
            String normalizedDetails = (detailsJson == null || detailsJson.trim().isEmpty()) ? null : detailsJson.trim();

            AuditLog auditLog = AuditLog.builder()
                    .actorId(actorId != null ? actorId : "ANONYMOUS")
                    .actorRole(actorRole)
                    .actionType(actionType)
                    .targetEntityType(targetEntityType)
                    .targetEntityId(targetEntityId)
                    .ipAddress(ipAddress)
                    .userAgent(userAgent)
                    .status("SUCCESS")
                    .detailsJson(normalizedDetails)
                    .createdAt(new Date())
                    .build();

            auditLogRepository.save(auditLog);
            log.info("[AUDIT] Action: {} by Actor: {} on Target: {}/{}", actionType, actorId, targetEntityType, targetEntityId);
        } catch (Exception e) {
            log.error("[AUDIT] Không thể lưu bản ghi AuditLog", e);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logSensitivePiiAccess(String actorId, String targetUserId, String formCode, String ipAddress) {
        String details = String.format("{\"formCode\":\"%s\",\"targetUserId\":\"%s\"}", formCode, targetUserId);
        logAction(actorId, null, "VIEW_SENSITIVE_PII", "USER_PROFILE", targetUserId, ipAddress, null, details);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditLog> getAuditLogs(String actionType, String actorId, String status, Pageable pageable) {
        return auditLogRepository.searchLogs(actionType, actorId, status, pageable);
    }
}
