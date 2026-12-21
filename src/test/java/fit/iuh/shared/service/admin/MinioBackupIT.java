package fit.iuh.shared.service.admin;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.shared.configuration.MinioProperties;
import fit.iuh.shared.service.admin.support.StorageBackupWriter;
import io.minio.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.mock.env.MockEnvironment;

@EnabledIfEnvironmentVariable(named = "ADMIN_IT_MINIO_ACCESS", matches = ".+")
class MinioBackupIT {
    @Test
    void archiveAndRestoreRealObjectBytesToSeparateBucket() throws Exception {
        var client =
                MinioClient.builder()
                        .endpoint(
                                System.getenv()
                                        .getOrDefault(
                                                "ADMIN_IT_MINIO_ENDPOINT", "http://localhost:9000"))
                        .credentials(
                                System.getenv("ADMIN_IT_MINIO_ACCESS"),
                                System.getenv("ADMIN_IT_MINIO_SECRET"))
                        .build();
        String source = "admin-it-source-" + UUID.randomUUID();
        String destination = "admin-it-restore-" + UUID.randomUUID();
        var buckets = List.of(source, destination);
        try {
            for (String bucket : buckets)
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            byte[] content = new byte[] {0, 1, 2, 3, 4, (byte) 255};
            String key = "templates/nested/proof.docx";
            client.putObject(
                    PutObjectArgs.builder().bucket(source).object(key).stream(
                                    new ByteArrayInputStream(content), content.length, -1)
                            .build());
            var properties = new MinioProperties();
            properties.setBucketName(source);
            var writer =
                    new StorageBackupWriter(
                            client,
                            properties,
                            new MockEnvironment().withProperty("storage.provider", "minio"));
            var output = new ByteArrayOutputStream();
            try (var zip = new ZipOutputStream(output)) {
                writer.write(zip);
            }
            try (var zip = new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
                assertEquals("storage/" + key, zip.getNextEntry().getName());
                byte[] restored = zip.readAllBytes();
                assertArrayEquals(content, restored);
                client.putObject(
                        PutObjectArgs.builder().bucket(destination).object(key).stream(
                                        new ByteArrayInputStream(restored), restored.length, -1)
                                .build());
            }
            try (var object =
                    client.getObject(
                            GetObjectArgs.builder().bucket(destination).object(key).build())) {
                assertArrayEquals(content, object.readAllBytes());
            }
        } finally {
            for (String bucket : buckets) {
                if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                    continue;
                for (var item :
                        client.listObjects(
                                ListObjectsArgs.builder().bucket(bucket).recursive(true).build())) {
                    client.removeObject(
                            RemoveObjectArgs.builder()
                                    .bucket(bucket)
                                    .object(item.get().objectName())
                                    .build());
                }
                client.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
            }
        }
    }
}
