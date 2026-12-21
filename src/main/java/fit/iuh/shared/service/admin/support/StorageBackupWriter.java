package fit.iuh.shared.service.admin.support;

import fit.iuh.shared.configuration.MinioProperties;
import io.minio.*;
import java.nio.file.*;
import java.util.zip.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Ghi bản sao lưu kho file vào file zip. */
@Component
@RequiredArgsConstructor
public class StorageBackupWriter {
    private final MinioClient minio;
    private final MinioProperties config;
    private final Environment environment;

    public void write(ZipOutputStream zip) throws Exception {
        if ("local".equals(environment.getProperty("storage.provider", "minio"))) {
            Path root =
                    Path.of(environment.getProperty("storage.base-path", "./storage"))
                            .toAbsolutePath()
                            .normalize();
            if (!Files.isDirectory(root))
                throw new IllegalStateException("Storage directory missing");
            try (var files = Files.walk(root)) {
                for (Path file :
                        files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                                .toList()) {
                    if (!file.toRealPath().startsWith(root.toRealPath()))
                        throw new IllegalStateException("Invalid storage path");
                    String key = root.relativize(file).toString().replace('\\', '/');
                    zip.putNextEntry(new ZipEntry("storage/" + key));
                    Files.copy(file, zip);
                    zip.closeEntry();
                }
            }
        } else {
            for (var result :
                    minio.listObjects(
                            ListObjectsArgs.builder()
                                    .bucket(config.getBucketName())
                                    .recursive(true)
                                    .build())) {
                var item = result.get();
                if (item.isDir()) continue;
                String key = item.objectName();
                if (key.startsWith("/")
                        || key.contains("\\")
                        || java.util.Arrays.asList(key.split("/")).contains("..")) {
                    throw new IllegalStateException("Unsafe object key");
                }
                zip.putNextEntry(new ZipEntry("storage/" + key));
                try (var data =
                        minio.getObject(
                                GetObjectArgs.builder()
                                        .bucket(config.getBucketName())
                                        .object(key)
                                        .build())) {
                    data.transferTo(zip);
                }
                zip.closeEntry();
            }
        }
    }
}
