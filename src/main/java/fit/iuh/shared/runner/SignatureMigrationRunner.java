package fit.iuh.shared.runner;

import fit.iuh.shared.service.storage.support.SignatureStore;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Chuyển ảnh chữ ký cũ (data URL base64 trong DB) lên kho file một lần, khi khởi động. Chỉ đụng
 * dòng còn "data:image/…", chạy lại không sao; dòng nào không lưu lên kho được thì giữ nguyên (vẫn
 * đọc được).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignatureMigrationRunner {

    private final JdbcTemplate jdbc;

    /** bảng, cột khoá, cột chữ ký — khớp các trường gắn SignatureImageConverter. */
    static final List<String[]> COLUMNS =
            List.<String[]>of(new String[] {"users", "user_id", "signature_url"});

    @EventListener(ApplicationReadyEvent.class)
    public void migrate() {
        int moved = 0;
        for (String[] c : COLUMNS) {
            try {
                var rows =
                        jdbc.queryForList(
                                "SELECT "
                                        + c[1]
                                        + " AS k, "
                                        + c[2]
                                        + " AS v FROM "
                                        + c[0]
                                        + " WHERE "
                                        + c[2]
                                        + " LIKE 'data:image/%'");
                for (var r : rows) {
                    String stored = SignatureStore.toStored((String) r.get("v"));
                    if (stored != null && stored.startsWith(SignatureStore.PREFIX))
                        moved +=
                                jdbc.update(
                                        "UPDATE "
                                                + c[0]
                                                + " SET "
                                                + c[2]
                                                + " = ? WHERE "
                                                + c[1]
                                                + " = ?",
                                        stored,
                                        r.get("k"));
                }
            } catch (Exception e) {
                log.warn("Chuyển chữ ký {}.{} lỗi: {}", c[0], c[2], e.getMessage());
            }
        }
        if (moved > 0) log.info("Đã chuyển {} ảnh chữ ký từ DB lên kho file.", moved);
    }
}
