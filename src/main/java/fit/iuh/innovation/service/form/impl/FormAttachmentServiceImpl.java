package fit.iuh.innovation.service.form.impl;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.FormAttachmentService;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Cài đặt {@link FormAttachmentService}. Link lâu dài cần cả chữ ký hợp lệ của file đính kèm lẫn
 * phiên đăng nhập của ứng dụng.
 */
@Service
public class FormAttachmentServiceImpl implements FormAttachmentService {
    private final FileStorageService storage;
    private final StorageProperties properties;
    private final byte[] signingKey;

    /**
     * @param signingKey khóa ký link đính kèm (mặc định dùng khóa ký JWT)
     */
    public FormAttachmentServiceImpl(
            FileStorageService storage,
            StorageProperties properties,
            @Value("${app.attachments.signing-key:${jwt.signerKey}}") String signingKey) {
        this.storage = storage;
        this.properties = properties;
        this.signingKey = signingKey.getBytes(StandardCharsets.UTF_8);
    }

    public Map<String, String> upload(MultipartFile file) {
        if (file == null || file.isEmpty()) throw invalid("Chọn tệp đính kèm có dữ liệu.");
        if (file.getSize() > properties.getMaxFileSize())
            throw invalid("Tệp đính kèm vượt quá dung lượng cho phép.");
        String name = Objects.requireNonNullElse(file.getOriginalFilename(), "tep-dinh-kem");
        name = name.replace('\\', '/');
        name =
                name.substring(name.lastIndexOf('/') + 1)
                        .replaceAll("[\\p{Cntrl}]", "_")
                        .replace("..", "_")
                        .strip();
        if (name.isBlank()) name = "tep-dinh-kem";
        if (name.length() > 180) throw invalid("Tên tệp đính kèm quá dài (tối đa 180 ký tự).");
        requireAllowedType(name);
        String key = "attachments/" + UUID.randomUUID() + "/" + name;
        // Xác định cấu hình trước khi ghi,
        // để URL công khai sai không để lại file tải lên mồ côi.
        Map<String, String> value = descriptor(key);
        try (var stream = file.getInputStream()) {
            storage.store(stream, key.substring(0, key.lastIndexOf('/')), name);
        } catch (java.io.IOException error) {
            throw invalid("Không đọc được tệp đính kèm tải lên.");
        }
        return value;
    }

    public OpenedFile open(String token) {
        String key = verify(token);
        String name = key.substring(key.lastIndexOf('/') + 1);
        String lower = name.toLowerCase(Locale.ROOT);
        MediaType type =
                lower.endsWith(".pdf")
                        ? MediaType.APPLICATION_PDF
                        : lower.endsWith(".png")
                                ? MediaType.IMAGE_PNG
                                : lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                                        ? MediaType.IMAGE_JPEG
                                        : MediaType.APPLICATION_OCTET_STREAM;
        return new OpenedFile(storage.loadAsResource(key), name, type);
    }

    /**
     * Bỏ qua URL client gửi: chỉ cấp link cho giá trị đính kèm đã ký và đã được tải lên trước đó.
     */
    public Map<String, Object> resolve(List<MarkerFieldSchema> fields, Map<String, Object> input) {
        Map<String, Object> result = new LinkedHashMap<>(input == null ? Map.of() : input);
        for (var field : fields) {
            Object raw = result.get(field.name());
            if ("file".equals(field.type()) && !MarkerValueValidator.empty(raw)) {
                List<?> files = raw instanceof List<?> list ? list : List.of(raw);
                List<Map<String, String>> resolved = new ArrayList<>();
                for (Object file : files) {
                    if (!(file instanceof Map<?, ?> value)
                            || !(value.get("fileToken") instanceof String token))
                        throw invalid(
                                "Tệp ở “"
                                        + field.label()
                                        + "” chưa có liên kết hợp lệ. Vui lòng tải lại tệp.");
                    String key = verify(token);
                    if (!key.equals(value.get("fileKey")))
                        throw invalid("Thông tin tệp đính kèm không khớp.");
                    resolved.add(descriptor(key));
                }
                result.put(field.name(), resolved);
            } else if (("table".equals(field.type()) || "repeat".equals(field.type()))
                    && raw instanceof List<?> rows) {
                List<Object> resolved = new ArrayList<>();
                for (Object row : rows) {
                    if (!(row instanceof Map<?, ?> cells)) {
                        resolved.add(row);
                        continue;
                    }
                    Map<String, Object> values = new LinkedHashMap<>();
                    cells.forEach(
                            (key, value) -> {
                                if (key instanceof String name) values.put(name, value);
                            });
                    resolved.add(resolve(field.columns(), values));
                }
                result.put(field.name(), resolved);
            }
        }
        return result;
    }

    /**
     * Các file đính kèm có trong giá trị biểu mẫu đã lưu (kể cả trong bảng): chỉ file đã ký và đã
     * tải lên, mỗi file một lần.
     */
    public List<Map<String, String>> collect(Object values) {
        Map<String, Map<String, String>> found = new LinkedHashMap<>();
        collect(values, found);
        return new ArrayList<>(found.values());
    }

    private void collect(Object node, Map<String, Map<String, String>> found) {
        if (node instanceof Map<?, ?> map) {
            if (map.get("fileToken") instanceof String token
                    && map.get("fileKey") instanceof String key) {
                try {
                    if (verify(token).equals(key))
                        found.putIfAbsent(
                                key,
                                Map.of(
                                        "fileName",
                                        key.substring(key.lastIndexOf('/') + 1),
                                        "fileToken",
                                        token));
                } catch (MarkerTemplateValidationException ignored) {
                    // link bị sửa hoặc không phải của hệ thống: không liệt kê
                }
                return;
            }
            map.values().forEach(value -> collect(value, found));
        } else if (node instanceof Collection<?> items) {
            items.forEach(value -> collect(value, found));
        }
    }

    private Map<String, String> descriptor(String key) {
        validateKey(key);
        String payload =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(key.getBytes(StandardCharsets.UTF_8));
        String token =
                payload
                        + "."
                        + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(payload));
        String base = properties.getPublicAppUrl().replaceAll("/+$", "");
        try {
            URI uri = URI.create(base);
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) {
            throw invalid("Chưa cấu hình địa chỉ hệ thống hợp lệ cho liên kết tệp đính kèm.");
        }
        return Map.of(
                "fileName",
                key.substring(key.lastIndexOf('/') + 1),
                "fileKey",
                key,
                "fileToken",
                token,
                "fileUrl",
                base + "/form-attachments/" + token);
    }

    private String verify(String token) {
        if (token == null || token.length() > 4096)
            throw invalid("Liên kết tệp đính kèm không hợp lệ.");
        try {
            String[] parts = token.split("\\.", -1);
            if (parts.length != 2
                    || !MessageDigest.isEqual(
                            sign(parts[0]), Base64.getUrlDecoder().decode(parts[1])))
                throw new IllegalArgumentException();
            String key =
                    new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            validateKey(key);
            return key;
        } catch (IllegalArgumentException error) {
            throw invalid("Liên kết tệp đính kèm không hợp lệ hoặc đã bị thay đổi.");
        }
    }

    private static void validateKey(String key) {
        if (!key.matches("attachments/[a-f0-9-]{36}/[^/\\\\\\p{Cntrl}]+") || key.contains(".."))
            throw invalid("Đường dẫn tệp đính kèm không hợp lệ.");
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return mac.doFinal(("form-attachment-v1:" + payload).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException error) {
            throw new IllegalStateException("Không ký được liên kết tệp đính kèm.", error);
        }
    }

    /**
     * Định dạng tệp minh chứng được nhận (tài liệu, bảng tính, trình chiếu, ảnh, video, tệp nén).
     */
    static final java.util.List<String> ALLOWED_EXTENSIONS =
            java.util.List.of(
                    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf",
                    "txt", "csv", "png", "jpg", "jpeg", "gif", "webp", "mp4", "zip", "rar", "7z");

    static void requireAllowedType(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext))
            throw invalid(
                    "Định dạng tệp không được hỗ trợ"
                            + (ext.isEmpty() ? "" : " (." + ext + ")")
                            + ". Chỉ nhận: "
                            + String.join(", ", ALLOWED_EXTENSIONS)
                            + ".");
    }

    private static MarkerTemplateValidationException invalid(String message) {
        return new MarkerTemplateValidationException(message);
    }
}
