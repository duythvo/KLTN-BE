package fit.iuh.innovation.service.council;

import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CouncilEligibilityTest {
    static User user(String pid, String... roles) {
        return User.builder().id(pid).personalId(pid).fullName(pid)
                .roles(Arrays.stream(roles).map(r -> Role.builder().name(r).build()).collect(Collectors.toSet())).build();
    }

    @Test void lecturerCanSit() { assertTrue(CouncilEligibility.canSit(user("gv1", "GIANG_VIEN"), "tk")); }
    @Test void lecturerWithSecretaryRoleCanSit() { assertTrue(CouncilEligibility.canSit(user("gv3", "GIANG_VIEN", "THU_KY"), "tk")); }
    @Test void creatorCannotSit() {
        assertFalse(CouncilEligibility.canSit(user("gv1", "GIANG_VIEN"), "gv1"));
        assertTrue(CouncilEligibility.reason(user("gv1", "GIANG_VIEN"), "gv1").contains("Người tạo"));
    }
    @Test void adminRolesCannotSit() {
        for (String admin : new String[]{"ADMIN", "QUAN_TRI_VIEN_KHOA", "QUAN_TRI_VIEN_QLKH_HTQT", "ADMIN_TCHC"})
            assertFalse(CouncilEligibility.canSit(user("x", "GIANG_VIEN", admin), "tk"), admin);
    }
    @Test void nonLecturerCannotSit() { assertFalse(CouncilEligibility.canSit(user("tchc", "ADMIN_TCHC"), "qlkh")); }
    @Test void disabledCannotSit() {
        User u = user("gv2", "GIANG_VIEN"); u.setDisabled(true);
        assertFalse(CouncilEligibility.canSit(u, "tk"));
    }
}
