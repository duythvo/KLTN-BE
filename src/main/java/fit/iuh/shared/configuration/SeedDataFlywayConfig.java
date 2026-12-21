package fit.iuh.shared.configuration;

import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Dữ liệu test (db/seed — R__Seed_test_data) chỉ chạy khi SEED_TEST_DATA=true; mặc định không đụng
 * tới database. Mật khẩu chung của tài khoản test lấy từ SEED_TEST_PASSWORD.
 */
@Configuration
public class SeedDataFlywayConfig {

    @Bean
    FlywayConfigurationCustomizer seedTestDataLocation(
            @Value("${app.seed-test-data:false}") boolean seed) {
        return config -> {
            // seed đã chạy trước đây rồi tắt: lịch sử còn "Seed test data" nhưng không còn trong
            // locations → bỏ qua, đừng chặn khởi động.
            // versioned:missing: DB đã chạy V2_39 từ một bản chưa push (khác file trên main, nên
            // file của main đổi thành V2_40).
            // ("*:future" là mặc định của Flyway, giữ lại)
            // shortcut: versioned:missing giấu mọi migration lạ trong DB, khi file V2_39 kia được
            // push vào repo thì bỏ pattern này
            config.ignoreMigrationPatterns("*:future", "repeatable:missing", "versioned:missing");
            if (!seed) return;
            List<Location> locations = new ArrayList<>(List.of(config.getLocations()));
            locations.add(new Location("classpath:db/seed"));
            config.locations(locations.toArray(Location[]::new));
        };
    }
}
