package fit.iuh.shared.util;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Per-request durations of the slow steps (read, validate, storage, db…), sent back in the standard
 * {@code Server-Timing} response header (shown by the browser's DevTools, Network → Timing) and
 * logged. Bound to the request thread: {@link ServerTimingAdvice} writes the header, {@link
 * ServerTimingFilter} clears it.
 */
public final class ServerTiming {
    private static final ThreadLocal<ServerTiming> CURRENT = new ThreadLocal<>();

    private final long started = System.nanoTime();
    private long last = started;
    private final Map<String, Double> steps = new LinkedHashMap<>();

    private ServerTiming() {}

    /**
     * Starts measuring for the current request (replaces an earlier measurement of the same
     * request).
     */
    public static ServerTiming start() {
        var timing = new ServerTiming();
        CURRENT.set(timing);
        return timing;
    }

    public static ServerTiming current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }

    /** Time since the previous mark (or the start) is added to {@code step}. */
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
