package fit.iuh.innovation.service.form;

import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;

class TemplateModuleAccessTest {
    private static void as(String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("u", "x", AuthorityUtils.createAuthorityList(roles)));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void eachModuleManagesOnlyItsOwnTemplates() {
        as("ROLE_ADMIN_TCHC");
        assertTrue(TemplateModuleAccess.canManage("EES:MAU_01"));
        assertFalse(TemplateModuleAccess.canManage("MAU_1"));
        assertThrows(AppException.class, () -> TemplateModuleAccess.require(null));

        as("ROLE_QUAN_TRI_VIEN_QLKH_HTQT");
        assertTrue(TemplateModuleAccess.canManage("MAU_2"));
        assertFalse(TemplateModuleAccess.canManage("ees:MAU_07_DON_VI"));

        as("ROLE_QUAN_TRI_VIEN_HE_THONG");
        assertTrue(TemplateModuleAccess.canManage("EES:MAU_01") && TemplateModuleAccess.canManage("MAU_1"));
    }

    @Test void aVersionCannotMoveATemplateToTheOtherModule() {
        as("ROLE_ADMIN");
        assertThrows(AppException.class, () -> TemplateModuleAccess.requireSameModule("EES:MAU_01", "MAU_1"));
        assertDoesNotThrow(() -> TemplateModuleAccess.requireSameModule("EES:MAU_01", "EES:MAU_02"));
    }
}
