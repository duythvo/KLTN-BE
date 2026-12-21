package fit.iuh.innovation.service.form.support;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class TemplateModuleAccessTest {
    private static void as(String... roles) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "u", "x", AuthorityUtils.createAuthorityList(roles)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyQlkhAndAdminManageInnovationTemplates() {
        as("ROLE_QUAN_TRI_VIEN_QLKH_HTQT");
        assertTrue(TemplateModuleAccess.canManage("MAU_2"));
        assertDoesNotThrow(() -> TemplateModuleAccess.require("MAU_1"));

        as("ROLE_GIANG_VIEN");
        assertFalse(TemplateModuleAccess.canManage("MAU_1"));
        assertThrows(AppException.class, () -> TemplateModuleAccess.require(null));

        as("ROLE_ADMIN");
        assertTrue(TemplateModuleAccess.canManage("MAU_1"));
    }

    @Test
    void evaluationTemplateTypesAreRefused() {
        as("ROLE_ADMIN");
        assertFalse(TemplateModuleAccess.canManage("EES:MAU_01"));
        assertThrows(AppException.class, () -> TemplateModuleAccess.require("ees:MAU_07_DON_VI"));
    }
}
