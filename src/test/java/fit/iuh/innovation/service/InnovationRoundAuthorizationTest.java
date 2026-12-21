package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.controller.innovation.InnovationRoundController;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class InnovationRoundAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean
        InnovationRoundService service() {
            return mock(InnovationRoundService.class);
        }

        @Bean
        InnovationRoundController controller(InnovationRoundService service) {
            return new InnovationRoundController(
                    service,
                    mock(fit.iuh.innovation.service.innovation.support.PhaseChangeNotifier.class));
        }
    }

    @Test
    void onlyRoundAdministratorsCanActivate() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var controller = context.getBean(InnovationRoundController.class);
            var service = context.getBean(InnovationRoundService.class);
            for (var role : new String[] {"GIANG_VIEN", "QUAN_TRI_VIEN_KHOA", "TV_HOI_DONG"}) {
                SecurityContextHolder.getContext()
                        .setAuthentication(
                                new UsernamePasswordAuthenticationToken(
                                        "user",
                                        "unused",
                                        AuthorityUtils.createAuthorityList("ROLE_" + role)));
                assertThrows(
                        AccessDeniedException.class,
                        () -> controller.activateInnovationRound("round"));
            }
            verifyNoInteractions(service);
            for (var role : new String[] {"ADMIN", "ADMIN", "QUAN_TRI_VIEN_QLKH_HTQT"}) {
                SecurityContextHolder.getContext()
                        .setAuthentication(
                                new UsernamePasswordAuthenticationToken(
                                        "admin",
                                        "unused",
                                        AuthorityUtils.createAuthorityList("ROLE_" + role)));
                assertDoesNotThrow(() -> controller.activateInnovationRound("round"));
            }
            verify(service, times(3)).activateInnovationRound("round");
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
