package fit.iuh.shared.configuration;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Cấu hình Spring Security: endpoint công khai, xác thực JWT, phân quyền theo vai trò, CORS. */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * ADMIN bao gồm mọi vai trò: một tài khoản admin dùng được toàn bộ hai phân hệ mà không phải
     * gắn từng vai trò. Áp dụng cho mọi kiểm tra theo token; thao tác gắn với đơn vị cụ thể vẫn
     * kiểm tra theo người dùng trong DB.
     */
    @Bean
    static org.springframework.security.access.hierarchicalroles.RoleHierarchy roleHierarchy() {
        return org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl
                .withDefaultRolePrefix()
                .role("ADMIN")
                .implies("GIANG_VIEN", "QUAN_TRI_VIEN_KHOA", "THU_KY", "QUAN_TRI_VIEN_QLKH_HTQT")
                .build();
    }

    @org.springframework.beans.factory.annotation.Value(
            "${app.cors.allowed-origins:http://localhost:5173}")
    private List<String> allowedOrigins;

    private final String[] PUBLIC_ENDPOINTS = {
        "/auth/token", "/auth/introspect", "/auth/logout", "/auth/refresh"
    };

    @Autowired private CustomJwtDecoder customJwtDecoder;

    /**
     * Tư cách thành viên hội đồng (sáng kiến / hội đồng trường) — nạp lười: chỉ hỏi DB khi người
     * gọi không có vai trò của phân hệ.
     */
    @Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    fit.iuh.innovation.security.CouncilAccessEvaluator>
            councilAccess;

    private static boolean hasAnyRole(
            org.springframework.security.core.Authentication auth, String... roles) {
        if (auth == null || !auth.isAuthenticated()) return false;
        for (var a : auth.getAuthorities())
            for (String r : roles) if (("ROLE_" + r).equals(a.getAuthority())) return true;
        return false;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity httpSecurity) throws Exception {

        httpSecurity
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(
                        request ->
                                request.requestMatchers(HttpMethod.OPTIONS, "/**")
                                        .permitAll()
                                        .requestMatchers(HttpMethod.POST, PUBLIC_ENDPOINTS)
                                        .permitAll()
                                        // KLTN-AI gọi BE: không có JWT, InternalAiController
                                        // tự kiểm X-Internal-Key (ai.inbound-key)
                                        .requestMatchers(HttpMethod.GET, "/internal/ai/**")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.GET, "/swagger-ui/**", "/v3/api-docs/**")
                                        .permitAll()
                                        // tách phân hệ: chỉ vai trò thuộc phân hệ mới gọi được API
                                        // của phân hệ đó (nhiều vai trò thì vào nhiều phân hệ)
                                        // thành viên hội đồng (tạm thời theo hội đồng,
                                        // không còn là vai trò) vào được phân hệ của hội đồng mình
                                        .requestMatchers(
                                                "/api/innovations/**",
                                                "/api/innovation-rounds/**",
                                                "/api/councils/**",
                                                "/api/scoring-rule-sets/**",
                                                "/api/documents/**")
                                        .access(
                                                (auth, ctx) ->
                                                        new org.springframework.security
                                                                .authorization
                                                                .AuthorizationDecision(
                                                                hasAnyRole(
                                                                                auth.get(),
                                                                                fit.iuh.shared
                                                                                        .constant
                                                                                        .PredefinedRole
                                                                                        .INNOVATION_ROLES)
                                                                        || councilAccess
                                                                                .getObject()
                                                                                .hasAnyMembership()))
                                        .anyRequest()
                                        .authenticated())
                .oauth2ResourceServer(
                        oauth2 ->
                                oauth2.jwt(
                                                jwt ->
                                                        jwt.decoder(customJwtDecoder)
                                                                .jwtAuthenticationConverter(
                                                                        jwtAuthenticationConverter()))
                                        .authenticationEntryPoint(
                                                new JwtAuthenticationEntryPoint()));

        return httpSecurity.build();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter jwtGrantedAuthoritiesConverter =
                new JwtGrantedAuthoritiesConverter();
        jwtGrantedAuthoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter jwtAuthenticationConverter = new JwtAuthenticationConverter();
        // mở rộng vai trò theo phân cấp ngay khi đọc token:
        // cả chỗ kiểm tra thẳng danh sách vai trò (không qua @PreAuthorize) cũng thấy ADMIN có đủ
        var hierarchy = roleHierarchy();
        jwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(
                jwt ->
                        java.util.List.copyOf(
                                hierarchy.getReachableGrantedAuthorities(
                                        jwtGrantedAuthoritiesConverter.convert(jwt))));

        return jwtAuthenticationConverter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOriginPatterns(
                allowedOrigins != null && !allowedOrigins.isEmpty()
                        ? allowedOrigins
                        : List.of("http://localhost:5173"));
        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}
