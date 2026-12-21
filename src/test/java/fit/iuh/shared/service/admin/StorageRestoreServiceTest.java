package fit.iuh.shared.service.admin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.configuration.BackupProperties;
import fit.iuh.shared.configuration.MinioProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.admin.StorageRestoreService.Mode;
import fit.iuh.shared.service.admin.StorageRestoreService.State;
import fit.iuh.shared.service.admin.impl.StorageRestoreServiceImpl;
import io.minio.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class StorageRestoreServiceTest {
    @TempDir Path root;
    MinioProperties minioProperties = new MinioProperties();
    MinioClient client = mock(MinioClient.class);
    StorageRestoreService service;

    @BeforeEach
    void setup() {
        service = build(client);
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("admin", "", "ROLE_ADMIN"));
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    StorageRestoreService build(MinioClient minio) {
        var config = new BackupProperties();
        config.setDirectory(root.toString());
        return new StorageRestoreServiceImpl(
                minio,
                minioProperties,
                config,
                mock(AdminAuditRepository.class),
                new MockEnvironment().withProperty("storage.provider", "minio"));
    }

    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    String upload(byte[] data) {
        String id = UUID.randomUUID().toString();
        long offset = 0;
        for (int i = 0; i < data.length; i += 7) {
            byte[] part = Arrays.copyOfRange(data, i, Math.min(data.length, i + 7));
            offset = service.appendChunk(id, offset, new ByteArrayInputStream(part));
        }
        assertEquals(data.length, offset);
        return id;
    }

    @Test
    void chunksReassembleAndResendOverwritesSameRange() throws Exception {
        String id = UUID.randomUUID().toString();
        assertEquals(3, service.appendChunk(id, 0, new ByteArrayInputStream(new byte[] {1, 2, 3})));
        assertEquals(3, service.appendChunk(id, 0, new ByteArrayInputStream(new byte[] {1, 2, 3})));
        assertEquals(5, service.appendChunk(id, 3, new ByteArrayInputStream(new byte[] {4, 5})));
        assertArrayEquals(
                new byte[] {1, 2, 3, 4, 5},
                Files.readAllBytes(root.resolve("restore-" + id + ".zip.part")));
        var gap =
                assertThrows(
                        AppException.class,
                        () -> service.appendChunk(id, 9, new ByteArrayInputStream(new byte[] {6})));
        assertEquals(ErrorCode.RESTORE_UPLOAD_INVALID, gap.getErrorCode());
    }

    @Test
    void rejectsBadUploadIdNonZipAndZipWithoutStorage() throws Exception {
        assertThrows(
                AppException.class,
                () ->
                        service.appendChunk(
                                "../../etc", 0, new ByteArrayInputStream(new byte[] {1})));
        var notZip =
                assertThrows(
                        AppException.class,
                        () -> service.start(upload("hello".getBytes()), Mode.OVERWRITE, false));
        assertEquals(ErrorCode.RESTORE_UPLOAD_INVALID, notZip.getErrorCode());
        var empty =
                assertThrows(
                        AppException.class,
                        () ->
                                service.start(
                                        upload(zip(Map.of("database.dump", new byte[] {1}))),
                                        Mode.OVERWRITE,
                                        false));
        assertEquals(ErrorCode.RESTORE_EMPTY, empty.getErrorCode());
        var unsafe =
                assertThrows(
                        AppException.class,
                        () ->
                                service.start(
                                        upload(zip(Map.of("storage/../x", new byte[] {1}))),
                                        Mode.OVERWRITE,
                                        false));
        assertEquals(ErrorCode.RESTORE_UPLOAD_INVALID, unsafe.getErrorCode());
    }

    /**
     * Chạy với MinIO thật: ADMIN_IT_MINIO_ACCESS / ADMIN_IT_MINIO_SECRET (/
     * ADMIN_IT_MINIO_ENDPOINT).
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "ADMIN_IT_MINIO_ACCESS", matches = ".+")
    void modesAgainstRealMinio() throws Exception {
        var real =
                MinioClient.builder()
                        .endpoint(
                                System.getenv()
                                        .getOrDefault(
                                                "ADMIN_IT_MINIO_ENDPOINT", "http://localhost:9000"))
                        .credentials(
                                System.getenv("ADMIN_IT_MINIO_ACCESS"),
                                System.getenv("ADMIN_IT_MINIO_SECRET"))
                        .build();
        String bucket = "admin-it-restore-" + UUID.randomUUID();
        minioProperties.setBucketName(bucket);
        service = build(real);
        try {
            real.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            put(real, bucket, "a/same.docx", "same");
            put(real, bucket, "a/changed.docx", "old");
            put(real, bucket, "extra.json", "extra");
            put(real, bucket, "evaluations/p1/kept.pdf", "evaluation");
            byte[] backup =
                    zip(
                            new LinkedHashMap<>(
                                    Map.of(
                                            "README.txt",
                                            "x".getBytes(),
                                            "database.dump",
                                            "db".getBytes(),
                                            "storage/a/same.docx",
                                            "same".getBytes(),
                                            "storage/a/changed.docx",
                                            "new!".getBytes(),
                                            "storage/b/missing.pdf",
                                            "missing".getBytes(),
                                            "storage/signatures/u.png",
                                            "sig".getBytes())));

            var status = runToEnd(upload(backup), Mode.MISSING_ONLY, false);
            assertEquals(
                    List.of(3, 1, 0, 2),
                    List.of(
                            status.getTotal(),
                            status.getAdded(),
                            status.getOverwritten(),
                            status.getSkipped()));
            assertEquals("old", get(real, bucket, "a/changed.docx"));
            assertEquals("missing", get(real, bucket, "b/missing.pdf"));

            status = runToEnd(upload(backup), Mode.MIRROR, true);
            assertEquals(
                    List.of(0, 1, 2, 1),
                    List.of(
                            status.getAdded(),
                            status.getOverwritten(),
                            status.getIdentical(),
                            status.getDeleted()));
            assertEquals("old", get(real, bucket, "a/changed.docx"), "dry run must not write");

            status = runToEnd(upload(backup), Mode.MIRROR, false);
            assertEquals(
                    List.of(1, 2, 1, 0),
                    List.of(
                            status.getOverwritten(),
                            status.getIdentical(),
                            status.getDeleted(),
                            status.getFailed()));
            assertEquals("new!", get(real, bucket, "a/changed.docx"));
            assertThrows(Exception.class, () -> get(real, bucket, "extra.json"));
            assertEquals(
                    "evaluation",
                    get(real, bucket, "evaluations/p1/kept.pdf"),
                    "MIRROR không xoá file của Đánh giá");
            assertThrows(
                    Exception.class,
                    () -> get(real, bucket, "signatures/u.png"),
                    "không nạp file của Đánh giá");
            try (var files = Files.list(root)) {
                assertEquals(0, files.count(), "upload removed after run");
            }
        } finally {
            for (var item :
                    real.listObjects(
                            ListObjectsArgs.builder().bucket(bucket).recursive(true).build())) {
                real.removeObject(
                        RemoveObjectArgs.builder()
                                .bucket(bucket)
                                .object(item.get().objectName())
                                .build());
            }
            real.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
        }
    }

    StorageRestoreService.Status runToEnd(String uploadId, Mode mode, boolean dryRun)
            throws InterruptedException {
        var status = service.start(uploadId, mode, dryRun);
        for (int i = 0; i < 200 && status.getState() == State.RUNNING; i++) Thread.sleep(50);
        assertEquals(State.COMPLETED, status.getState());
        return status;
    }

    static void put(MinioClient c, String bucket, String key, String text) throws Exception {
        byte[] b = text.getBytes();
        c.putObject(
                PutObjectArgs.builder().bucket(bucket).object(key).stream(
                                new ByteArrayInputStream(b), b.length, -1)
                        .build());
    }

    static String get(MinioClient c, String bucket, String key) throws Exception {
        try (var in = c.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return new String(in.readAllBytes());
        }
    }
}
