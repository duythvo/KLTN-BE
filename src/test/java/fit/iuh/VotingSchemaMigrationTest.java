package fit.iuh;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

public class VotingSchemaMigrationTest {

    @Test
    void applyVotingMigration() throws Exception {
        String url =
                "jdbc:postgresql://ep-aged-snow-aznd89lg-pooler.c-3.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require";
        String user = "neondb_owner";
        String pass = "npg_uh8CiPM7sbZw";

        InputStream is =
                getClass().getResourceAsStream("/db/migration/V2_0__anonymous_voting_tables.sql");
        if (is == null) {
            throw new IllegalStateException(
                    "Không tìm thấy file /db/migration/V2_0__anonymous_voting_tables.sql");
        }
        String sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);

        System.out.println(
                ">>> Đang áp dụng DDL Phase 6 (Anonymous Voting) vào Neon PostgreSQL...");
        try (Connection conn = DriverManager.getConnection(url, user, pass);
                Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
            System.out.println(">>> ĐÃ TẠO BẢNG PHIÊN BỎ PHIẾU VÀ PHIẾU BẦU THÀNH CÔNG!");
        }
    }
}
