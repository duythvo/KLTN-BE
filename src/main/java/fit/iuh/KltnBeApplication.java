package fit.iuh;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@EnableCaching
@SpringBootApplication
public class KltnBeApplication {

    public static void main(String[] args) {
        SpringApplication.run(KltnBeApplication.class, args);
    }

}
