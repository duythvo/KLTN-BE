package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.AdminAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAuditRepository extends JpaRepository<AdminAuditEvent, String> {}
