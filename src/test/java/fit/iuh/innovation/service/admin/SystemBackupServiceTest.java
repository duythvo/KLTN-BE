package fit.iuh.innovation.service.admin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.innovation.repository.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.shared.configuration.BackupProperties;
import fit.iuh.shared.configuration.MinioProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.*;
import fit.iuh.shared.repository.user.*;
import fit.iuh.shared.service.admin.PostgresBackupWriter;
import fit.iuh.shared.service.admin.StorageBackupWriter;
import fit.iuh.shared.service.admin.SystemBackupService;
import fit.iuh.shared.service.admin.SystemBackupServiceImpl;
import io.minio.MinioClient;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class SystemBackupServiceTest {
    @TempDir Path root;
    SystemBackupRepository backups = mock(SystemBackupRepository.class);
    AdminAuditRepository audit = mock(AdminAuditRepository.class);
    PostgresBackupWriter postgres = mock(PostgresBackupWriter.class);
    StorageBackupWriter storage = mock(StorageBackupWriter.class);
    BackupProperties config = new BackupProperties();
    SystemBackupService service;

    @BeforeEach
    void setup() {
        config.setDirectory(root.toString());
        service = new SystemBackupServiceImpl(backups, audit, config, postgres, storage);
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("admin", "", "ROLE_ADMIN"));
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    SystemBackup job(SystemBackup.Type type) {
        var job = new SystemBackup();
        job.setId(UUID.randomUUID().toString());
        job.setName(job.getId() + ".zip");
        job.setType(type);
        job.setStatus(SystemBackup.Status.IN_PROGRESS);
        job.setCreatedAt(Instant.now());
        job.setCreatedBy("admin");
        return job;
    }

    @Test
    void failureNeverPublishesPartialBackupAndRemovesTemporaryFiles() throws Exception {
        var job = job(SystemBackup.Type.FULL);
        doAnswer(
                        call -> {
                            Files.writeString(call.getArgument(0), "partial");
                            throw new java.io.IOException("test failure");
                        })
                .when(postgres)
                .write(any());
        service.execute(job);
        assertEquals(SystemBackup.Status.FAILED, job.getStatus());
        assertNotNull(job.getError());
        try (var files = Files.list(root)) {
            assertEquals(0, files.count());
        }
        verifyNoInteractions(storage);
        when(backups.findById(job.getId())).thenReturn(Optional.of(job));
        assertThrows(AppException.class, () -> service.download(job.getId()));
    }

    @Test
    void storageBackupIsValidZipWithChecksum() throws Exception {
        var job = job(SystemBackup.Type.STORAGE);
        doAnswer(
                        call -> {
                            ZipOutputStream zip = call.getArgument(0);
                            zip.putNextEntry(new ZipEntry("storage/proof.txt"));
                            zip.write("proof".getBytes());
                            zip.closeEntry();
                            return null;
                        })
                .when(storage)
                .write(any());
        service.execute(job);
        assertEquals(SystemBackup.Status.COMPLETED, job.getStatus());
        assertEquals(64, job.getSha256().length());
        assertTrue(job.getSizeBytes() > 0);
        try (var zip = new ZipFile(root.resolve(job.getName()).toFile())) {
            assertNotNull(zip.getEntry("storage/proof.txt"));
        }
        verifyNoInteractions(postgres);
    }

    @Test
    void localStoragePreservesNestedObjectKeysAndBytes() throws Exception {
        Path storageRoot = root.resolve("files");
        Files.createDirectories(storageRoot.resolve("templates"));
        Files.write(storageRoot.resolve("templates/a.docx"), new byte[] {0, 1, 2, 3});
        var environment =
                new MockEnvironment()
                        .withProperty("storage.provider", "local")
                        .withProperty("storage.base-path", storageRoot.toString());
        var writer =
                new StorageBackupWriter(
                        mock(MinioClient.class), new MinioProperties(), environment);
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            writer.write(zip);
        }
        try (var zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            assertEquals("storage/templates/a.docx", zip.getNextEntry().getName());
            assertArrayEquals(new byte[] {0, 1, 2, 3}, zip.readAllBytes());
        }
    }

    @Test
    void storageBackupKeepsEveryFile() throws Exception {
        Path storageRoot = root.resolve("files");
        for (String key :
                List.of(
                        "templates/r1/mau1.docx",
                        "attachments/x.pdf",
                        "decisions/d.pdf",
                        "evaluations/p1/dossier-scans/k/a.pdf",
                        "templates/evaluation/forms/M01.docx",
                        "signatures/u1.png")) {
            Files.createDirectories(storageRoot.resolve(key).getParent());
            Files.write(storageRoot.resolve(key), key.getBytes());
        }
        var environment =
                new MockEnvironment()
                        .withProperty("storage.provider", "local")
                        .withProperty("storage.base-path", storageRoot.toString());
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            new StorageBackupWriter(mock(MinioClient.class), new MinioProperties(), environment)
                    .write(zip);
        }
        var names = new java.util.TreeSet<String>();
        try (var zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry())
                names.add(e.getName());
        }
        assertEquals(
                new java.util.TreeSet<>(
                        List.of(
                                "storage/attachments/x.pdf",
                                "storage/decisions/d.pdf",
                                "storage/evaluations/p1/dossier-scans/k/a.pdf",
                                "storage/signatures/u1.png",
                                "storage/templates/evaluation/forms/M01.docx",
                                "storage/templates/r1/mau1.docx")),
                names);
    }

    @Test
    void databaseDumpTakesTheWholeDatabase() {
        var command = PostgresBackupWriter.dumpArguments();
        assertFalse(
                command.stream().anyMatch(a -> a.startsWith("--exclude-table")),
                String.join(" ", command));
    }

    @Test
    void secondJobAndDeletingRunningJobAreRejected() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(
                        call -> {
                            entered.countDown();
                            release.await(5, TimeUnit.SECONDS);
                            return null;
                        })
                .when(storage)
                .write(any());
        var first = service.create(SystemBackup.Type.STORAGE, "first");
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertThrows(
                    AppException.class, () -> service.create(SystemBackup.Type.STORAGE, "second"));
            when(backups.findById(first.getId())).thenReturn(Optional.of(first));
            assertThrows(AppException.class, () -> service.delete(first.getId()));
        } finally {
            release.countDown();
            var running =
                    (java.util.concurrent.atomic.AtomicBoolean)
                            org.springframework.test.util.ReflectionTestUtils.getField(
                                    service, "running");
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (running.get() && System.nanoTime() < deadline) Thread.sleep(10);
            assertFalse(running.get());
        }
    }

    @Test
    void restartMarksInterruptedJobsAsFailed() {
        var job = job(SystemBackup.Type.DATABASE);
        when(backups.findByStatus(SystemBackup.Status.IN_PROGRESS)).thenReturn(List.of(job));
        service.recoverInterruptedJobs();
        assertEquals(SystemBackup.Status.FAILED, job.getStatus());
        verify(backups).save(job);
    }

    @Test
    void unknownBackupCannotBeDownloadedOrDeleted() {
        when(backups.findById("missing")).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.download("missing"));
        assertThrows(AppException.class, () -> service.delete("missing"));
    }
}
