package fit.iuh.innovation.service.council.support;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CouncilEligibilityTest {
    static User user(String pid, String... roles) {
        return User.builder()
                .id(pid)
                .personalId(pid)
                .fullName(pid)
                .roles(
                        Arrays.stream(roles)
                                .map(r -> Role.builder().name(r).build())
                                .collect(Collectors.toSet()))
                .build();
    }

    @Test
    void lecturerCanSit() {
        assertTrue(CouncilEligibility.canSit(user("gv1", "GIANG_VIEN"), "tk"));
    }

    @Test
    void lecturerWithSecretaryRoleCanSit() {
        assertTrue(CouncilEligibility.canSit(user("gv3", "GIANG_VIEN", "THU_KY"), "tk"));
    }

    @Test
    void creatorCanSit() { // 2026-12-14: người lập hội đồng ngồi được trong hội đồng mình lập
        assertTrue(CouncilEligibility.canSit(user("gv1", "GIANG_VIEN"), "gv1"));
        assertNull(CouncilEligibility.reason(user("gv1", "GIANG_VIEN"), "gv1"));
    }

    @Test
    void lecturerWithAdminRolesCanSit() { // giảng viên kiêm chức vụ quản trị
        for (String admin :
                new String[] {
                    "ADMIN", "QUAN_TRI_VIEN_KHOA", "QUAN_TRI_VIEN_QLKH_HTQT", "ADMIN_TCHC"
                })
            assertTrue(CouncilEligibility.canSit(user("x", "GIANG_VIEN", admin), "x"), admin);
    }

    @Test
    void adminWithoutLecturerRoleCannotSit() {
        for (String admin : new String[] {"ADMIN", "QUAN_TRI_VIEN_KHOA", "QUAN_TRI_VIEN_QLKH_HTQT"})
            assertFalse(CouncilEligibility.canSit(user("x", admin), "tk"), admin);
    }

    @Test
    void nonLecturerCannotSit() {
        assertFalse(CouncilEligibility.canSit(user("tchc", "ADMIN_TCHC"), "qlkh"));
    }

    @Test
    void disabledCannotSit() {
        User u = user("gv2", "GIANG_VIEN");
        u.setDisabled(true);
        assertFalse(CouncilEligibility.canSit(u, "tk"));
    }
}
