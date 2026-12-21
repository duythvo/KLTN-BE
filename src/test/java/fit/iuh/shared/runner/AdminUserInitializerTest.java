package fit.iuh.shared.runner;

import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Commit;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.test.context.ActiveProfiles("devdb")
@SpringBootTest
public class AdminUserInitializerTest {

    @Autowired private AdminUserInitializer adminUserInitializer;

    @Autowired private UserRepository userRepository;

    @Test
    @Transactional
    @Commit
    public void testInitUsers() {
        System.out.println("========== RUNNING ADMIN USER INITIALIZER ==========");
        adminUserInitializer.run();
        userRepository
                .findAll()
                .forEach(
                        u -> {
                            System.out.println(
                                    "USER IN DB: "
                                            + u.getPersonalId()
                                            + " | name: "
                                            + u.getFullName()
                                            + " | roles: "
                                            + (u.getRoles() != null ? u.getRoles().size() : 0));
                        });
        System.out.println("========== FINISHED ADMIN USER INITIALIZER ==========");
    }
}
