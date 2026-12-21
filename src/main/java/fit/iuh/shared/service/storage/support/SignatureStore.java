package fit.iuh.shared.service.storage.support;

import fit.iuh.shared.service.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Ảnh chữ ký nằm trên kho file (MinIO / local), DB chỉ giữ khoá "sig:signatures/&lt;sha256&gt;.png"
 * — trước đây mỗi ảnh (~30 KB base64) bị kéo từ DB theo mọi truy vấn tài khoản / hồ sơ. Trong code
 * vẫn là data URL như cũ (converter đổi khi ghi / đọc), nên nghiệp vụ không đổi. File đặt tên theo
 * nội dung → bản sao lúc ký dùng chung file, không ghi trùng. Kho file lỗi khi ghi → giữ data URL
 * trong DB (dạng cũ, vẫn đọc được); lỗi khi đọc → coi như chưa có chữ ký.
 */
@Slf4j
@Component
public class SignatureStore {

    public static final String PREFIX = "sig:";
    private static final String DIR = "signatures";
    private static final int CACHE_SIZE = 500;

    private static volatile FileStorageService storage;

    /** khoá → data URL (file không bao giờ đổi nội dung nên cache an toàn). */
    private static final Map<String, String> CACHE =
            Collections.synchronizedMap(
                    new LinkedHashMap<>(64, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, String> e) {
                            return size() > CACHE_SIZE;
                        }
                    });

    /** khoá đã có trên kho (khỏi tải lên lại trong phiên chạy này). */
    private static final Set<String> STORED = ConcurrentHashMap.newKeySet();

    public SignatureStore(FileStorageService fileStorage) {
        storage = fileStorage;
    }

    /**
     * data URL → khoá trên kho (tải lên nếu chưa có); giá trị khác (khoá, rỗng, dữ liệu lạ) giữ
     * nguyên.
     */
    public static String toStored(String value) {
        if (value == null || !value.startsWith("data:image/") || storage == null) return value;
        int comma = value.indexOf(',');
        if (comma < 0 || !value.substring(0, comma).endsWith(";base64")) return value;
        try {
            byte[] bytes = Base64.getDecoder().decode(value.substring(comma + 1));
            String ext = value.startsWith("data:image/jpeg") ? "jpg" : "png";
            String name =
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
                            + "."
                            + ext;
            String key = DIR + "/" + name;
            if (!STORED.contains(key)) {
                storage.store(new ByteArrayInputStream(bytes), DIR, name);
                STORED.add(key);
            }
            CACHE.put(key, value);
            return PREFIX + key;
        } catch (Exception e) {
            log.warn("Không lưu được ảnh chữ ký lên kho file — giữ trong DB: {}", e.getMessage());
            return value;
        }
    }

    /** Khoá trên kho → data URL (cache); giá trị cũ dạng data URL trả nguyên. */
    public static String toDataUrl(String value) {
        if (value == null || !value.startsWith(PREFIX)) return value;
        String key = value.substring(PREFIX.length());
        String hit = CACHE.get(key);
        if (hit != null) return hit;
        if (storage == null) return null;
        try (var in = storage.loadAsResource(key).getInputStream()) {
            String mime = key.endsWith(".jpg") ? "image/jpeg" : "image/png";
            String url =
                    "data:"
                            + mime
                            + ";base64,"
                            + Base64.getEncoder().encodeToString(in.readAllBytes());
            CACHE.put(key, url);
            STORED.add(key);
            return url;
        } catch (Exception e) {
            log.warn("Không đọc được ảnh chữ ký {}: {}", key, e.getMessage());
            return null;
        }
    }
}
