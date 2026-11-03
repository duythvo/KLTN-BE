package fit.iuh.repository;

import fit.iuh.entity.AdminAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAuditRepository extends JpaRepository<AdminAuditEvent, String> {}
