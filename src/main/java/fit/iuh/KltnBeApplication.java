package fit.iuh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Điểm khởi động ứng dụng Spring Boot của hệ thống quản lý sáng kiến (KLTN-BE). */
@EnableCaching
@SpringBootApplication
@EnableScheduling
public class KltnBeApplication {

    /**
     * Giờ Việt Nam cho toàn bộ JVM: mốc hạn (TIMESTAMP không múi giờ), câu báo "hết hạn lúc ...",
     * lịch nhắc hạn.
     */
    public static final String ZONE = "Asia/Ho_Chi_Minh";

    public static void main(String[] args) {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(ZONE));
        SpringApplication.run(KltnBeApplication.class, args);
    }
}
