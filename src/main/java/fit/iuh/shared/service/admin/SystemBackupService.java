package fit.iuh.shared.service.admin;

import fit.iuh.shared.configuration.BackupProperties;
import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.shared.exception.*;
import fit.iuh.innovation.repository.SystemBackupRepository;
import fit.iuh.innovation.repository.AdminAuditRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

public interface SystemBackupService {
    void recoverInterruptedJobs();
    Page<SystemBackup> list(int page, int size, SystemBackup.Type type, SystemBackup.Status status, String keyword);
    SystemBackup create(SystemBackup.Type type, String description);
    void execute(SystemBackup job);
    Path download(String id);
    void delete(String id);
}
