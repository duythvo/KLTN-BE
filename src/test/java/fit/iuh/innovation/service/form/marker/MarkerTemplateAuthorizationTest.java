package fit.iuh.innovation.service.form.marker;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.controller.form.MarkerTemplateController;
import fit.iuh.innovation.service.form.MarkerTemplateService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class MarkerTemplateAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean
        TemplateSourceResolver sourceResolver() {
            return mock(TemplateSourceResolver.class);
        }

        @Bean
        MarkerTemplateService service() {
            return mock(MarkerTemplateService.class);
        }

        @Bean
        MarkerTemplateController controller(MarkerTemplateService service) {
            return new MarkerTemplateController(service);
        }
    }

    @Test
    void onlyTemplateAdministratorsCanUpload() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var controller = context.getBean(MarkerTemplateController.class);
            var service = context.getBean(MarkerTemplateService.class);
            clearInvocations(service);
            SecurityContextHolder.getContext()
                    .setAuthentication(
                            new UsernamePasswordAuthenticationToken(
                                    "user",
                                    "unused",
                                    AuthorityUtils.createAuthorityList("ROLE_VIEN_CHUC")));
            assertThrows(AccessDeniedException.class, () -> controller.create(null, null, null));
            verifyNoInteractions(service);
            SecurityContextHolder.getContext()
                    .setAuthentication(
                            new UsernamePasswordAuthenticationToken(
                                    "admin",
                                    "unused",
                                    AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
            assertDoesNotThrow(() -> controller.create(null, null, null));
            verify(service).create(null, null, null);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
