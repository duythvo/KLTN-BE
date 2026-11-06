package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.SystemBackup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SystemBackupRepository extends JpaRepository<SystemBackup, String> {
    List<SystemBackup> findByStatus(SystemBackup.Status status);
}
