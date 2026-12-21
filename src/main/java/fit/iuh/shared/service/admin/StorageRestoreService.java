package fit.iuh.shared.service.admin;

import io.minio.*;
import java.io.InputStream;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import lombok.Getter;

/**
 * Nạp lại kho tệp MinIO từ file ZIP sao lưu (loại STORAGE hoặc FULL — mục storage/&lt;khoá&gt;).
 * File ZIP được tải lên theo từng mảnh (để lọt giới hạn kích thước request của nginx / proxy), sau
 * đó chạy nền; trạng thái lần chạy gần nhất đọc qua {@link #status()}.
 */
public interface StorageRestoreService {
    /**
     * MISSING_ONLY: chỉ thêm file chưa có; OVERWRITE: thêm + ghi đè file khác nội dung; MIRROR: như
     * OVERWRITE và xoá file không có trong bản sao lưu.
     */
    enum Mode {
        MISSING_ONLY,
        OVERWRITE,
        MIRROR
    }

    /** Trạng thái lượt khôi phục. */
    enum State {
        RUNNING,
        COMPLETED,
        FAILED
    }

    /**
     * Tiến độ lượt khôi phục gần nhất (chế độ, chạy thử hay thật, người chạy, thời gian, kết quả).
     */
    @Getter
    class Status {
        public final Mode mode;
        public final boolean dryRun;
        public final String startedBy;
        public final Instant startedAt = Instant.now();
        public volatile State state = State.RUNNING;
        public volatile Instant finishedAt;
        public volatile int total,
                processed,
                added,
                overwritten,
                identical,
                skipped,
                deleted,
                failed;
        public final List<String> failedKeys = Collections.synchronizedList(new ArrayList<>());
        public volatile String error;

        public Status(Mode mode, boolean dryRun, String startedBy) {
            this.mode = mode;
            this.dryRun = dryRun;
            this.startedBy = startedBy;
        }

        public void fail(String key) {
            failed++;
            if (failedKeys.size() < 50) failedKeys.add(key);
        }

        public String summary() {
            return (dryRun ? "[chạy thử] " : "")
                    + mode
                    + ": +"
                    + added
                    + " ~"
                    + overwritten
                    + " ="
                    + identical
                    + " bỏ qua "
                    + skipped
                    + " xoá "
                    + deleted
                    + " lỗi "
                    + failed;
        }
    }

    /** Trạng thái lượt khôi phục gần nhất (null nếu chưa chạy lần nào). */
    Status status();

    /**
     * Ghi thêm một mảnh vào file tải lên; offset phải bằng số byte đã nhận (gửi lại mảnh cũ thì ghi
     * đè đúng chỗ).
     */
    long appendChunk(String uploadId, long offset, InputStream body);

    /** Kiểm tra file ZIP đã tải lên rồi chạy nền việc nạp vào MinIO. */
    Status start(String uploadId, Mode mode, boolean dryRun);
}
