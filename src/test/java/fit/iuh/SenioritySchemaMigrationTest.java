package fit.iuh;

import org.junit.jupiter.api.Test;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

public class SenioritySchemaMigrationTest {

    @Test
    void applySeniorityMigration() throws Exception {
        String url = "jdbc:postgresql://ep-aged-snow-aznd89lg-pooler.c-3.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require";
        String user = "neondb_owner";
        String pass = "npg_uh8CiPM7sbZw";

        InputStream is = getClass().getResourceAsStream("/db/migration/V2_1__seniority_and_historical_awards.sql");
        if (is == null) {
            throw new IllegalStateException("Không tìm thấy file /db/migration/V2_1__seniority_and_historical_awards.sql");
        }
        String sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);

        System.out.println(">>> Đang áp dụng DDL Phase 7 (Seniority & Historical Awards) vào Neon PostgreSQL...");
        try (Connection conn = DriverManager.getConnection(url, user, pass);
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            System.out.println(">>> ĐÃ TẠO BẢNG ees_service_periods VÀ ees_historical_awards THÀNH CÔNG!");
        }
    }
}

