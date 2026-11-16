package fit.iuh.innovation.controller;

import fit.iuh.innovation.controller.council.CouncilController;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GĐ4 - Hợp đồng ủy quyền ở tầng controller:
 * mọi endpoint của CouncilController phải có @PreAuthorize,
 * endpoint quản lý phải giữ vai trò admin cấp, endpoint đọc/chấm
 * phải mở cho vai trò thành viên hội đồng. (Chống vô tình bỏ @PreAuthorize.)
 */
class CouncilControllerAuthorizationContractTest {

    private static final List<Class<? extends java.lang.annotation.Annotation>> MAPPINGS =
            List.of(GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    /** Các endpoint QUẢN LÝ (ghi) — phải giữ ít nhất một vai trò admin cấp. */
    private static final Map<String, String> MANAGE_ENDPOINTS = Map.of(
            "createDepartmentCouncil", "TRUONG_KHOA",
            "createSchoolCouncil", "QUAN_TRI_VIEN_QLKH_HTQT",
            "updateCouncil", "QUAN_TRI_VIEN_HE_THONG",
            "addMember", "QUAN_TRI_VIEN_HE_THONG",
            "removeMember", "QUAN_TRI_VIEN_HE_THONG",
            "assignInnovations", "QUAN_TRI_VIEN_HE_THONG",
            "removeInnovationAssignment", "QUAN_TRI_VIEN_HE_THONG",
            "completeCouncil", "QUAN_TRI_VIEN_HE_THONG",
            "decideInnovation", "QUAN_TRI_VIEN_HE_THONG",
            "deleteCouncil", "QUAN_TRI_VIEN_HE_THONG"
    );

    /** Endpoint dành cho thành viên hội đồng (đọc + chấm điểm) — phải có vai trò TV_HOI_DONG. */
    private static final List<String> COUNCIL_MEMBER_ENDPOINTS = List.of(
            "getCouncils", "getCouncil", "getCouncilInnovations",
            "getCouncilResults", "scoreInnovation", "updateScore", "deleteScore",
            "getInnovationScores"
    );

    private List<Method> endpointMethods() {
        return List.of(CouncilController.class.getDeclaredMethods()).stream()
                .filter(m -> MAPPINGS.stream().anyMatch(a -> m.isAnnotationPresent(a)))
                .toList();
    }

    private String preAuthorizeOf(String methodName) {
        return endpointMethods().stream()
                .filter(m -> m.getName().equals(methodName))
                .findFirst()
                .map(m -> m.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class))
                .map(org.springframework.security.access.prepost.PreAuthorize::value)
                .orElseThrow(() -> new AssertionError("Không tìm thấy endpoint: " + methodName));
    }

    @Test
    void everyEndpoint_hasPreAuthorize() {
        List<Method> endpoints = endpointMethods();
        assertFalse(endpoints.isEmpty(), "CouncilController phải có endpoint");

        for (Method m : endpoints) {
            assertNotNull(
                    m.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class),
                    "Endpoint " + m.getName() + " thiếu @PreAuthorize");
        }
    }

    @Test
    void manageEndpoints_keepAdminLevelRoles() {
        for (Map.Entry<String, String> e : MANAGE_ENDPOINTS.entrySet()) {
            String expr = preAuthorizeOf(e.getKey());
            assertTrue(expr.contains("'" + e.getValue() + "'"),
                    e.getKey() + " phải giữ vai trò '" + e.getValue() + "' nhưng expr = " + expr);
        }
    }

    @Test
    void manageEndpoints_forbidPlainCouncilMemberRoles() {
        for (String name : MANAGE_ENDPOINTS.keySet()) {
            String expr = preAuthorizeOf(name);
            assertFalse(expr.contains("'TV_HOI_DONG'"),
                    name + " không được cấp quyền cho TV_HOI_DONG");
            assertFalse(expr.contains("'THU_KY'"),
                    name + " không được cấp quyền cho THU_KY");
        }
    }

    @Test
    void councilMemberEndpoints_allowCouncilMemberRoles() {
        for (String name : COUNCIL_MEMBER_ENDPOINTS) {
            String expr = preAuthorizeOf(name);
            assertTrue(expr.contains("'TV_HOI_DONG'"),
                    name + " phải cho phép TV_HOI_DONG nhưng expr = " + expr);
        }
    }

    /** "Hội đồng của tôi" depends on membership, not on a global role: any signed-in user may ask. */
    @Test
    void myCouncils_isOpenToEverySignedInUser() {
        assertTrue(preAuthorizeOf("getMyCouncils").contains("isAuthenticated()"));
    }
}
