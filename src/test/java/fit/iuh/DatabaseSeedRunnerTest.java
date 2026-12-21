package fit.iuh;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Runner tự động xóa sạch dữ liệu (TRUNCATE ALL 46 TABLES) và nạp lại toàn bộ dữ liệu mẫu (SEED ALL
 * DATA). Opt-in only: RUN_LEGACY_SEED_TEST=true and LEGACY_SEED_TEST_URL must point to local
 * kltn_seed_test.
 */
public class DatabaseSeedRunnerTest {

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
            named = "RUN_LEGACY_SEED_TEST",
            matches = "true")
    @DisplayName("Reset & Seed toàn bộ 46 bảng cơ sở dữ liệu IUH-EES")
    void resetAndSeedAllTables() throws Exception {
        String url = System.getenv("LEGACY_SEED_TEST_URL");
        if (url == null
                || !url.matches(
                        "jdbc:postgresql://(?:localhost|127\\.0\\.0\\.1):[0-9]+/kltn_seed_test"))
            throw new IllegalStateException("Explicit local kltn_seed_test database required");
        String user = System.getenv("LEGACY_SEED_TEST_USER");
        String pass = System.getenv("LEGACY_SEED_TEST_PASSWORD");

        InputStream is = getClass().getResourceAsStream("/sql/seed_all_tables.sql");
        if (is == null) {
            throw new IllegalStateException(
                    "Không tìm thấy file /sql/seed_all_tables.sql trên classpath");
        }
        String sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);

        System.out.println(">>> Đang kết nối tới Neon PostgreSQL...");
        try (Connection conn = DriverManager.getConnection(url, user, pass);
                Statement stmt = conn.createStatement()) {
            System.out.println(
                    ">>> Đang thực thi TRUNCATE 46 bảng & SEED TOÀN BỘ HỆ THỐNG ("
                            + sql.length()
                            + " ký tự)...");
            stmt.execute(sql);
            System.out.println(">>> RESET & SEED DATA THÀNH CÔNG 100%!");
        }
    }
}
