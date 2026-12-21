package fit.iuh.shared.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Thời gian của các bước chậm (đọc, kiểm tra, lưu trữ, db…) trong mỗi request, gửi lại trong header
 * chuẩn {@code Server-Timing} (xem ở DevTools của trình duyệt, Network → Timing) và ghi log. Gắn
 * với thread của request: {@link ServerTimingAdvice} ghi header, {@link ServerTimingFilter} dọn.
 */
public final class ServerTiming {
    private static final ThreadLocal<ServerTiming> CURRENT = new ThreadLocal<>();

    private final long started = System.nanoTime();
    private long last = started;
    private final Map<String, Double> steps = new LinkedHashMap<>();

    private ServerTiming() {}

    /** Bắt đầu đo cho request hiện tại (thay lần đo trước của cùng request). */
    public static ServerTiming start() {
        var timing = new ServerTiming();
        CURRENT.set(timing);
        return timing;
    }

    /** Số đo của request hiện tại (null nếu chưa bắt đầu đo). */
    public static ServerTiming current() {
        return CURRENT.get();
    }

    /** Xóa số đo khỏi thread hiện tại. */
    public static void clear() {
        CURRENT.remove();
    }

    /** Thời gian từ mốc trước (hoặc lúc bắt đầu) được cộng vào {@code step}. */
    public void mark(String step) {
        long now = System.nanoTime();
        steps.merge(step, (now - last) / 1e6, Double::sum);
        last = now;
    }

    private double total() {
        return (last - started) / 1e6;
    }

    /** {@code read;dur=3.1, validate;dur=40.2, …, total;dur=120.5} */
    public String header() {
        var parts = new LinkedHashMap<>(steps);
        parts.put("total", total());
        return parts.entrySet().stream()
                .map(e -> String.format(Locale.ROOT, "%s;dur=%.1f", e.getKey(), e.getValue()))
                .collect(Collectors.joining(", "));
    }

    /** {@code 120 ms (read 3, validate 40, storage 60, db 17)} */
    public String summary() {
        return String.format(
                Locale.ROOT,
                "%.0f ms (%s)",
                total(),
                steps.entrySet().stream()
                        .map(e -> String.format(Locale.ROOT, "%s %.0f", e.getKey(), e.getValue()))
                        .collect(Collectors.joining(", ")));
    }
}
