package fit.iuh.shared.service.cache;

import fit.iuh.shared.dto.response.PageResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

/** Đọc / ghi cache dạng JSON trên Redis. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RedisJsonCacheService {
    RedisTemplate<String, String> redisTemplate;
    ObjectMapper objectMapper;

    /** Đọc giá trị từ cache; không có hoặc lỗi (Redis tắt, dữ liệu hỏng) thì rỗng. */
    public <T> Optional<T> get(String key, Class<T> valueType) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, valueType));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /** Ghi giá trị vào cache với thời hạn {@code ttl}; lỗi thì bỏ qua (cache không bắt buộc). */
    public <T> void put(String key, T value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    /** Đọc một trang dữ liệu từ cache (giữ đúng kiểu phần tử). */
    public <T> Optional<PageResponse<T>> getPage(String key, Class<T> elementType) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return Optional.empty();
            }
            JavaType javaType =
                    objectMapper
                            .getTypeFactory()
                            .constructParametricType(PageResponse.class, elementType);
            return Optional.of(objectMapper.readValue(json, javaType));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    /** Ghi một trang dữ liệu vào cache; lỗi thì bỏ qua. */
    public <T> void putPage(String key, PageResponse<T> value, Duration ttl, Class<T> elementType) {
        try {
            objectMapper.getTypeFactory().constructParametricType(PageResponse.class, elementType);
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    /**
     * Xóa mọi khóa bắt đầu bằng {@code prefix}. SCAN duyệt keyspace theo từng lô nhỏ; KEYS sẽ chặn
     * Redis với mọi client trong lúc liệt kê toàn bộ khóa.
     */
    public void evictByPrefix(String prefix) {
        try (var cursor =
                redisTemplate.scan(
                        ScanOptions.scanOptions().match(prefix + "*").count(500).build())) {
            List<String> batch = new ArrayList<>();
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() == 500) {
                    redisTemplate.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) redisTemplate.delete(batch);
        } catch (Exception ignored) {
        }
    }
}
