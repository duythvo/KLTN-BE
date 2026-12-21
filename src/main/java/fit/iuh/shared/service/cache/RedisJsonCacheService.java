package fit.iuh.shared.service.cache;

import fit.iuh.shared.dto.response.PageResponse;
import java.time.Duration;
import java.util.Optional;

/** Đọc / ghi cache dạng JSON trên Redis. */
public interface RedisJsonCacheService {

    /** Đọc giá trị từ cache; không có hoặc lỗi (Redis tắt, dữ liệu hỏng) thì rỗng. */
    <T> Optional<T> get(String key, Class<T> valueType);

    /** Ghi giá trị vào cache với thời hạn {@code ttl}; lỗi thì bỏ qua (cache không bắt buộc). */
    <T> void put(String key, T value, Duration ttl);

    /** Đọc một trang dữ liệu từ cache (giữ đúng kiểu phần tử). */
    <T> Optional<PageResponse<T>> getPage(String key, Class<T> elementType);

    /** Ghi một trang dữ liệu vào cache; lỗi thì bỏ qua. */
    <T> void putPage(String key, PageResponse<T> value, Duration ttl, Class<T> elementType);

    /**
     * Xóa mọi khóa bắt đầu bằng {@code prefix}. SCAN duyệt keyspace theo từng lô nhỏ; KEYS sẽ chặn
     * Redis với mọi client trong lúc liệt kê toàn bộ khóa.
     */
    void evictByPrefix(String prefix);
}
