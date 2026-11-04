package fit.iuh.shared.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tiện ích serialize an toàn JSON cho PostgreSQL jsonb và logging.
 * Xử lý triệt để:
 * 1. Thread-safe ObjectMapper tái sử dụng.
 * 2. Hỗ trợ cặp Key-Value có giá trị null mà không bị ném NullPointerException (như Map.of()).
 * 3. Tự động escape các ký tự đặc biệt (dấu ngoặc kép, ký tự xuống dòng...).
 */
@Slf4j
public final class JsonUtils {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private JsonUtils() {}

    /**
     * Chuyển đổi Object / Map bất kỳ sang chuỗi JSON hợp lệ.
     */
    public static String toJson(Object object) {
        if (object == null) return null;
        try {
            return OBJECT_MAPPER.writeValueAsString(object);
        } catch (Exception e) {
            log.error("[JsonUtils] Lỗi serialize object sang JSON: {}", e.getMessage());
            return "{}";
        }
    }

    /**
     * Tạo chuỗi JSON an toàn từ các cặp key-value liên tiếp: k1, v1, k2, v2,...
     * Hỗ trợ giá trị value null mà không quăng NullPointerException như Map.of().
     */
    public static String mapToJson(Object... keyValues) {
        if (keyValues == null || keyValues.length == 0) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            String key = String.valueOf(keyValues[i]);
            Object value = (i + 1 < keyValues.length) ? keyValues[i + 1] : null;
            map.put(key, value);
        }
        return toJson(map);
    }
}

