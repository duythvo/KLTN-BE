package fit.iuh.shared.configuration;

import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Dữ liệu test (db/seed — R__Seed_test_data) chỉ chạy khi SEED_TEST_DATA=true; mặc định không đụng tới database.
 * Mật khẩu chung của tài khoản test lấy từ SEED_TEST_PASSWORD.
 */
@Configuration
public class SeedDataFlywayConfig {

    @Bean
    FlywayConfigurationCustomizer seedTestDataLocation(@Value("${app.seed-test-data:false}") boolean seed) {
        return config -> {
            // seed đã chạy trước đây rồi tắt: lịch sử còn "Seed test data" nhưng không còn trong locations → bỏ qua, đừng chặn khởi động
            // ("*:future" là mặc định của Flyway, giữ lại)
            if (!seed) { config.ignoreMigrationPatterns("*:future", "repeatable:missing"); return; }
            List<Location> locations = new ArrayList<>(List.of(config.getLocations()));
            locations.add(new Location("classpath:db/seed"));
            config.locations(locations.toArray(Location[]::new));
        };
    }
}
