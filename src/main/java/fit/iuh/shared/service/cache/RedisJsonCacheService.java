package fit.iuh.shared.service.cache;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import fit.iuh.shared.dto.response.PageResponse;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RedisJsonCacheService {
    RedisTemplate<String, String> redisTemplate;
    ObjectMapper objectMapper;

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

    public <T> void put(String key, T value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    public <T> Optional<PageResponse<T>> getPage(String key, Class<T> elementType) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null) {
                return Optional.empty();
            }
            JavaType javaType = objectMapper.getTypeFactory().constructParametricType(PageResponse.class, elementType);
            return Optional.of(objectMapper.readValue(json, javaType));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    public <T> void putPage(String key, PageResponse<T> value, Duration ttl, Class<T> elementType) {
        try {
            objectMapper.getTypeFactory().constructParametricType(PageResponse.class, elementType);
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (Exception ignored) {
        }
    }

    public void evictByPrefix(String prefix) {
        try {
            var keys = redisTemplate.keys(prefix + "*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception ignored) {
        }
    }
}