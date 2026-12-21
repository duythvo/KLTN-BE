package fit.iuh.shared.service.admin.impl;

import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.innovation.repository.SystemBackupRepository;
import fit.iuh.shared.configuration.BackupProperties;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.service.admin.SystemBackupService;
import fit.iuh.shared.service.admin.support.PostgresBackupWriter;
import fit.iuh.shared.service.admin.support.StorageBackupWriter;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Cài đặt {@link SystemBackupService}. */
@Service
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasAnyRole('ADMIN')")
public class SystemBackupServiceImpl implements SystemBackupService {
    private final SystemBackupRepository backups;
    private final AdminAuditRepository audit;
    private final BackupProperties config;
    private final PostgresBackupWriter postgres;
    private final StorageBackupWriter storage;
    private final AtomicBoolean running = new AtomicBoolean();

    @PostConstruct
    public void recoverInterruptedJobs() {
        for (var job : backups.findByStatus(SystemBackup.Status.IN_PROGRESS)) {
            job.setStatus(SystemBackup.Status.FAILED);
            job.setError("Máy chủ khởi động lại khi đang sao lưu");
            backups.save(job);
        }
    }

    public Page<SystemBackup> list(
            int page,
            int size,
            SystemBackup.Type type,
            SystemBackup.Status status,
            String keyword) {
        return backups.search(
                type,
                status,
                keyword == null ? "" : keyword.trim(),
                PageRequest.of(
                        Math.max(0, page),
                        Math.clamp(size, 1, 100),
                        Sort.by("createdAt").descending()));
    }

    public SystemBackup create(SystemBackup.Type type, String description) {
        if (!running.compareAndSet(false, true)) throw new AppException(ErrorCode.BACKUP_BUSY);
        try {
            var job = new SystemBackup();
            job.setId(UUID.randomUUID().toString());
            job.setType(type);
            job.setStatus(SystemBackup.Status.IN_PROGRESS);
            job.setName(
                    "kltn-" + type.name().toLowerCase(Locale.ROOT) + "-" + job.getId() + ".zip");
            job.setCreatedBy(SecurityContextHolder.getContext().getAuthentication().getName());
            job.setCreatedAt(Instant.now());
            job.setDescription(description);
            backups.save(job);
            audit.save(new AdminAuditEvent(job.getCreatedBy(), "BACKUP_STARTED", job.getId()));
            Thread.ofVirtual().name("backup-" + job.getId()).start(() -> execute(job));
            return job;
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    public void execute(SystemBackup job) {
        Path temporary = null;
        Path dump = null;
        try {
            Path root = Path.of(config.getDirectory()).toAbsolutePath().normalize();
            Files.createDirectories(root);
            temporary = root.resolve(job.getId() + ".part");
            if (job.getType() != SystemBackup.Type.STORAGE) {
                dump = root.resolve(job.getId() + ".dump");
                postgres.write(dump);
            }
            try (var zip = new ZipOutputStream(Files.newOutputStream(temporary))) {
                zip.putNextEntry(new ZipEntry("README.txt"));
                zip.write(
                        ("KLTN backup\nType: "
                                        + job.getType()
                                        + "\nCreated: "
                                        + job.getCreatedAt()
                                        + "\nDatabase: pg_restore --no-owner --no-acl --dbname=<new_database> database.dump\n"
                                        + "Storage: restore storage/ keys to the configured storage provider.\n"
                                        + "FULL captures database and storage sequentially; pause writes for a coordinated snapshot.\n")
                                .getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                if (dump != null) {
                    zip.putNextEntry(new ZipEntry("database.dump"));
                    Files.copy(dump, zip);
                    zip.closeEntry();
                }
                if (job.getType() != SystemBackup.Type.DATABASE) storage.write(zip);
            }
            var digest = MessageDigest.getInstance("SHA-256");
            try (var input = new DigestInputStream(Files.newInputStream(temporary), digest)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            job.setSha256(HexFormat.of().formatHex(digest.digest()));
            job.setSizeBytes(Files.size(temporary));
            Files.move(temporary, root.resolve(job.getName()), StandardCopyOption.REPLACE_EXISTING);
            job.setStatus(SystemBackup.Status.COMPLETED);
            backups.save(job);
            audit.save(new AdminAuditEvent(job.getCreatedBy(), "BACKUP_COMPLETED", job.getId()));
        } catch (Exception e) {
            log.error(
                    "Backup {} failed: {}: {}",
                    job.getId(),
                    e.getClass().getSimpleName(),
                    e.getMessage());
            job.setStatus(SystemBackup.Status.FAILED);
            job.setError(
                    "Không thể sao lưu. Kiểm tra PostgreSQL client, quyền truy cập CSDL và kho tệp.");
            backups.save(job);
            audit.save(new AdminAuditEvent(job.getCreatedBy(), "BACKUP_FAILED", job.getId()));
        } finally {
            for (Path path : new Path[] {temporary, dump}) {
                if (path != null)
                    try {
                        Files.deleteIfExists(path);
                    } catch (Exception e) {
                        log.warn("Cannot remove backup temporary file");
                    }
            }
            running.set(false);
        }
    }

    public Path download(String id) {
        var job = find(id);
        Path root = Path.of(config.getDirectory()).toAbsolutePath().normalize();
        Path file = root.resolve(job.getName()).normalize();
        if (job.getStatus() != SystemBackup.Status.COMPLETED
                || !file.startsWith(root)
                || !Files.isRegularFile(file)) {
            throw new AppException(ErrorCode.BACKUP_NOT_FOUND);
        }
        audit.save(
                new AdminAuditEvent(
                        SecurityContextHolder.getContext().getAuthentication().getName(),
                        "BACKUP_DOWNLOADED",
                        id));
        return file;
    }

    public void delete(String id) {
        var job = find(id);
        if (job.getStatus() == SystemBackup.Status.IN_PROGRESS)
            throw new AppException(ErrorCode.BACKUP_BUSY);
        Path root = Path.of(config.getDirectory()).toAbsolutePath().normalize();
        Path path = root.resolve(job.getName()).normalize();
        if (!path.startsWith(root)) throw new AppException(ErrorCode.BACKUP_NOT_FOUND);
        try {
            Files.deleteIfExists(path);
        } catch (Exception e) {
            throw new AppException(ErrorCode.BACKUP_FAILED);
        }
        backups.delete(job);
        audit.save(
                new AdminAuditEvent(
                        SecurityContextHolder.getContext().getAuthentication().getName(),
                        "BACKUP_DELETED",
                        id));
    }

    private SystemBackup find(String id) {
        return backups.findById(id).orElseThrow(() -> new AppException(ErrorCode.BACKUP_NOT_FOUND));
    }
}
