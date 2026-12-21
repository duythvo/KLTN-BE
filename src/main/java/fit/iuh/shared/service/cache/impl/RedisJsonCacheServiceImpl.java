package fit.iuh.shared.service.cache.impl;

import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.service.cache.RedisJsonCacheService;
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

/** Cài đặt {@link RedisJsonCacheService}. */
@Component
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RedisJsonCacheServiceImpl implements RedisJsonCacheService {
    RedisTemplate<String, String> redisTemplate;
    ObjectMapper objectMapper;

    @Override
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

    @Override
    public <T> void put(String key, T value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    @Override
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

    @Override
    public <T> void putPage(String key, PageResponse<T> value, Duration ttl, Class<T> elementType) {
        try {
            objectMapper.getTypeFactory().constructParametricType(PageResponse.class, elementType);
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    @Override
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
