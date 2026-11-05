package fit.iuh;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

/**
 * Runner tự động xóa sạch dữ liệu (TRUNCATE ALL 46 TABLES) và nạp lại toàn bộ dữ liệu mẫu (SEED ALL DATA).
 * Sử dụng lệnh:
 *   ./mvnw.cmd test -Dtest=DatabaseSeedRunnerTest
 */
public class DatabaseSeedRunnerTest {

    @Test
    @DisplayName("Reset & Seed toàn bộ 46 bảng cơ sở dữ liệu IUH-EES")
    void resetAndSeedAllTables() throws Exception {
        String url = "jdbc:postgresql://ep-aged-snow-aznd89lg-pooler.c-3.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require";
        String user = "neondb_owner";
        String pass = "npg_uh8CiPM7sbZw";

        InputStream is = getClass().getResourceAsStream("/sql/seed_all_tables.sql");
        if (is == null) {
            throw new IllegalStateException("Không tìm thấy file /sql/seed_all_tables.sql trên classpath");
        }
        String sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);

        System.out.println(">>> Đang kết nối tới Neon PostgreSQL...");
        try (Connection conn = DriverManager.getConnection(url, user, pass);
             Statement stmt = conn.createStatement()) {
            System.out.println(">>> Đang thực thi TRUNCATE 46 bảng & SEED TOÀN BỘ HỆ THỐNG (" + sql.length() + " ký tự)...");
            stmt.execute(sql);
            System.out.println(">>> RESET & SEED DATA THÀNH CÔNG 100%!");
        }
    }
}

