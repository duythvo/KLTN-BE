package fit.iuh.evaluation.archive;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Bộ nhớ tạm cho MỘT lần chốt bộ hồ sơ (một luồng, một transaction): các truy vấn giống nhau giữa các tài liệu (người đăng nhập,
 * mẫu đợt ghim, quyết định, hồ sơ khoa…) chỉ chạy một lần; dữ liệu theo từng người được nạp trước cho cả khoa.
 * Ngoài lần chốt ({@link #open()} chưa gọi) mọi {@link #get} gọi thẳng hàm nạp — xem trước / tải một file không đổi gì.
 */
public final class SnapshotMemo {
    private static final ThreadLocal<Map<Object, Object>> MEMO = new ThreadLocal<>();

    private SnapshotMemo() {}

    /** Đóng thì bỏ toàn bộ dữ liệu đã nhớ. */
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    /** Mở bộ nhớ cho lần chốt; đã mở (lồng nhau) thì dùng lại bộ đang có. */
    public static Scope open() {
        if (MEMO.get() != null) return () -> {};
        MEMO.set(new HashMap<>());
        return MEMO::remove;
    }

    public static boolean active() {
        return MEMO.get() != null;
    }

    /** Giá trị đã nhớ theo khoá (kể cả null); chưa có thì nạp rồi nhớ. Ngoài lần chốt: luôn nạp. */
    @SuppressWarnings("unchecked")
    public static <T> T get(Object key, Supplier<T> load) {
        Map<Object, Object> memo = MEMO.get();
        if (memo == null) return load.get();
        if (memo.containsKey(key)) return (T) memo.get(key);
        T value = load.get();
        memo.put(key, value);
        return value;
    }

    /** Nạp trước (dữ liệu cả khoa); ngoài lần chốt thì bỏ qua. */
    public static void put(Object key, Object value) {
        Map<Object, Object> memo = MEMO.get();
        if (memo != null) memo.put(key, value);
    }
}
