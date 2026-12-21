package fit.iuh.shared.service.admin;

import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.configuration.BackupProperties;
import fit.iuh.shared.configuration.MinioProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import io.minio.*;
import io.minio.errors.ErrorResponseException;
import java.io.InputStream;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Nạp lại kho tệp MinIO từ file ZIP sao lưu (loại STORAGE hoặc FULL — mục storage/&lt;khoá&gt;).
 * File ZIP được tải lên theo từng mảnh (để lọt giới hạn kích thước request của nginx / proxy), sau
 * đó chạy nền; trạng thái lần chạy gần nhất đọc qua {@link #status()}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasAnyRole('ADMIN')")
public class StorageRestoreService {
    /**
     * MISSING_ONLY: chỉ thêm file chưa có; OVERWRITE: thêm + ghi đè file khác nội dung; MIRROR: như
     * OVERWRITE và xoá file không có trong bản sao lưu.
     */
    public enum Mode {
        MISSING_ONLY,
        OVERWRITE,
        MIRROR
    }

    /** Trạng thái lượt khôi phục. */
    public enum State {
        RUNNING,
        COMPLETED,
        FAILED
    }

    static final long MAX_CHUNK_BYTES = 16L * 1024 * 1024;
    private static final String PREFIX = "storage/";
    private static final Pattern UPLOAD_ID = Pattern.compile("[0-9a-fA-F-]{36}");

    private final MinioClient minio;
    private final MinioProperties minioConfig;
    private final BackupProperties config;
    private final AdminAuditRepository audit;
    private final Environment environment;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile Status last;

    /**
     * Tiến độ lượt khôi phục gần nhất (chế độ, chạy thử hay thật, người chạy, thời gian, kết quả).
     */
    @Getter
    public static class Status {
        private final Mode mode;
        private final boolean dryRun;
        private final String startedBy;
        private final Instant startedAt = Instant.now();
        private volatile State state = State.RUNNING;
        private volatile Instant finishedAt;
        private volatile int total,
                processed,
                added,
                overwritten,
                identical,
                skipped,
                deleted,
                failed;
        private final List<String> failedKeys = Collections.synchronizedList(new ArrayList<>());
        private volatile String error;

        Status(Mode mode, boolean dryRun, String startedBy) {
            this.mode = mode;
            this.dryRun = dryRun;
            this.startedBy = startedBy;
        }

        void fail(String key) {
            failed++;
            if (failedKeys.size() < 50) failedKeys.add(key);
        }

        String summary() {
            return (dryRun ? "[chạy thử] " : "")
                    + mode
                    + ": +"
                    + added
                    + " ~"
                    + overwritten
                    + " ="
                    + identical
                    + " bỏ qua "
                    + skipped
                    + " xoá "
                    + deleted
                    + " lỗi "
                    + failed;
        }
    }

    /** Trạng thái lượt khôi phục gần nhất (null nếu chưa chạy lần nào). */
    public Status status() {
        return last;
    }

    /**
     * Ghi thêm một mảnh vào file tải lên; offset phải bằng số byte đã nhận (gửi lại mảnh cũ thì ghi
     * đè đúng chỗ).
     */
    public long appendChunk(String uploadId, long offset, InputStream body) {
        Path file = uploadFile(uploadId);
        try {
            if (offset == 0) cleanupStaleUploads(file);
            long current = Files.exists(file) ? Files.size(file) : 0;
            if (offset < 0 || offset > current)
                throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
            try (var channel =
                    java.nio.channels.FileChannel.open(
                            file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                channel.truncate(offset);
                channel.position(offset);
                byte[] buffer = new byte[64 * 1024];
                long written = 0;
                int read;
                while ((read = body.read(buffer)) != -1) {
                    written += read;
                    if (written > MAX_CHUNK_BYTES)
                        throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
                    channel.write(java.nio.ByteBuffer.wrap(buffer, 0, read));
                }
                return offset + written;
            }
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Restore upload chunk failed: {}", e.getMessage());
            throw new AppException(ErrorCode.RESTORE_FAILED);
        }
    }

    /** Kiểm tra file ZIP đã tải lên rồi chạy nền việc nạp vào MinIO. */
    public Status start(String uploadId, Mode mode, boolean dryRun) {
        if (!"minio".equals(environment.getProperty("storage.provider", "minio")))
            throw new AppException(ErrorCode.RESTORE_UNSUPPORTED);
        Path file = uploadFile(uploadId);
        if (!Files.isRegularFile(file)) throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
        if (!running.compareAndSet(false, true)) throw new AppException(ErrorCode.BACKUP_BUSY);
        try {
            var entries = storageEntries(file);
            var status =
                    new Status(
                            mode,
                            dryRun,
                            SecurityContextHolder.getContext().getAuthentication().getName());
            status.total = entries;
            last = status;
            audit.save(
                    new AdminAuditEvent(
                            status.startedBy,
                            "STORAGE_RESTORE_STARTED",
                            (dryRun ? "[chạy thử] " : "") + mode));
            Thread.ofVirtual().name("storage-restore").start(() -> run(file, status));
            return status;
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    /**
     * Số tệp trong storage/; ném lỗi nếu không phải ZIP hợp lệ, không có tệp nào hoặc có khoá không
     * an toàn.
     */
    private int storageEntries(Path file) {
        try (var zip = new ZipFile(file.toFile())) {
            int count = 0;
            for (var entry : Collections.list(zip.entries())) {
                if (isStorageFile(entry)) {
                    safeKey(entry);
                    count++;
                }
            }
            if (count == 0) throw new AppException(ErrorCode.RESTORE_EMPTY);
            return count;
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
        }
    }

    void run(Path file, Status status) {
        String bucket = minioConfig.getBucketName();
        State result = State.FAILED;
        try (var zip = new ZipFile(file.toFile())) {
            if (!status.dryRun
                    && !minio.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                minio.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            Set<String> keys = new HashSet<>();
            for (var entry : Collections.list(zip.entries())) {
                if (!isStorageFile(entry)) continue;
                String key = safeKey(entry);
                keys.add(key);
                try {
                    restoreOne(zip, entry, key, bucket, status);
                } catch (Exception e) {
                    log.error("Restore {} failed: {}", key, e.getMessage());
                    status.fail(key);
                }
                status.processed++;
            }
            if (status.mode == Mode.MIRROR) {
                for (var listed :
                        minio.listObjects(
                                ListObjectsArgs.builder().bucket(bucket).recursive(true).build())) {
                    var item = listed.get();
                    if (item.isDir() || keys.contains(item.objectName())) continue;
                    try {
                        if (!status.dryRun)
                            minio.removeObject(
                                    RemoveObjectArgs.builder()
                                            .bucket(bucket)
                                            .object(item.objectName())
                                            .build());
                        status.deleted++;
                    } catch (Exception e) {
                        status.fail(item.objectName());
                    }
                }
            }
            result = State.COMPLETED;
            audit.save(
                    new AdminAuditEvent(
                            status.startedBy, "STORAGE_RESTORE_COMPLETED", status.summary()));
        } catch (Exception e) {
            log.error(
                    "Storage restore failed: {}: {}", e.getClass().getSimpleName(), e.getMessage());
            status.error =
                    "Không thể khôi phục kho tệp. Kiểm tra kết nối MinIO và nhật ký máy chủ.";
            try {
                audit.save(
                        new AdminAuditEvent(
                                status.startedBy, "STORAGE_RESTORE_FAILED", status.summary()));
            } catch (Exception ignored) {
                log.warn("Cannot record restore failure");
            }
        } finally {
            try {
                Files.deleteIfExists(file);
            } catch (Exception e) {
                log.warn("Cannot remove restore upload");
            }
            running.set(false);
            status.finishedAt = Instant.now();
            status.state = result;
        }
    }

    private void restoreOne(ZipFile zip, ZipEntry entry, String key, String bucket, Status status)
            throws Exception {
        StatObjectResponse target = stat(bucket, key);
        if (target != null) {
            if (status.mode == Mode.MISSING_ONLY) {
                status.skipped++;
                return;
            }
            if (target.size() == entry.getSize()
                    && target.etag().replace("\"", "").equalsIgnoreCase(md5(zip, entry))) {
                status.identical++;
                return;
            }
        }
        if (!status.dryRun) {
            try (var in = zip.getInputStream(entry)) {
                minio.putObject(
                        PutObjectArgs.builder().bucket(bucket).object(key).stream(
                                        in, entry.getSize(), -1)
                                .build());
            }
        }
        if (target == null) status.added++;
        else status.overwritten++;
    }

    private StatObjectResponse stat(String bucket, String key) throws Exception {
        try {
            return minio.statObject(StatObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (ErrorResponseException e) {
            String code = e.errorResponse().code();
            if ("NoSuchKey".equals(code)
                    || "NoSuchObject".equals(code)
                    || "NoSuchBucket".equals(code)) return null;
            throw e;
        }
    }

    private static String md5(ZipFile zip, ZipEntry entry) throws Exception {
        var digest = MessageDigest.getInstance("MD5");
        try (var in = new java.security.DigestInputStream(zip.getInputStream(entry), digest)) {
            in.transferTo(java.io.OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** Tệp cần khôi phục: nằm trong storage/. */
    private static boolean isStorageFile(ZipEntry entry) {
        return !entry.isDirectory()
                && entry.getName().startsWith(PREFIX)
                && entry.getName().length() > PREFIX.length();
    }

    private static String safeKey(ZipEntry entry) {
        String key = entry.getName().substring(PREFIX.length());
        if (key.startsWith("/")
                || key.contains("\\")
                || Arrays.asList(key.split("/")).contains("..")) {
            throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
        }
        return key;
    }

    private Path uploadFile(String uploadId) {
        if (uploadId == null || !UPLOAD_ID.matcher(uploadId).matches())
            throw new AppException(ErrorCode.RESTORE_UPLOAD_INVALID);
        try {
            Path root = Path.of(config.getDirectory()).toAbsolutePath().normalize();
            Files.createDirectories(root);
            return root.resolve("restore-" + uploadId + ".zip.part");
        } catch (Exception e) {
            throw new AppException(ErrorCode.RESTORE_FAILED);
        }
    }

    /** Xoá file tải lên dở dang cũ hơn 1 ngày (lần tải bị bỏ giữa chừng). */
    private void cleanupStaleUploads(Path keep) {
        Instant cutoff = Instant.now().minusSeconds(86_400);
        try (var files = Files.list(keep.getParent())) {
            for (Path p :
                    files.filter(
                                    p ->
                                            p.getFileName().toString().startsWith("restore-")
                                                    && !p.equals(keep))
                            .toList()) {
                if (Files.getLastModifiedTime(p).toInstant().isBefore(cutoff))
                    Files.deleteIfExists(p);
            }
        } catch (Exception e) {
            log.warn("Cannot clean stale restore uploads: {}", e.getMessage());
        }
    }
}
