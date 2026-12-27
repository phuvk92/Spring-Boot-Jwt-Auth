package com.example.svgmanager.config;

import com.example.svgmanager.security.DeviceSessionFilter;
import com.example.svgmanager.security.InternalApiV2AuditFilter;
import com.example.svgmanager.security.JwtAccessDeniedHandler;
import com.example.svgmanager.security.JwtAuthenticationEntryPoint;
import com.example.svgmanager.security.KeycloakJwtAuthenticationConverter;
import com.example.svgmanager.service.UserDeviceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private final JwtAuthenticationEntryPoint unauthorizedHandler;
    private final JwtAccessDeniedHandler accessDeniedHandler;
    private final KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter;

    public SecurityConfig(
            JwtAuthenticationEntryPoint unauthorizedHandler,
            JwtAccessDeniedHandler accessDeniedHandler,
            KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter
    ) {
        this.unauthorizedHandler = unauthorizedHandler;
        this.accessDeniedHandler = accessDeniedHandler;
        this.keycloakJwtAuthenticationConverter = keycloakJwtAuthenticationConverter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${app.keycloak.realm:cutting}") String realm
    ) {
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        OAuth2TokenValidator<Jwt> issuerValidator = token -> {
            String issuer = token.getClaimAsString(JwtClaimNames.ISS);
            if (issuer != null && issuer.contains("/realms/" + realm)) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                    OAuth2ErrorCodes.INVALID_REQUEST,
                    "The iss claim does not match allowed realm",
                    null
            ));
        };
        jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                issuerValidator
        ));
        return jwtDecoder;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, UserDeviceService userDeviceService,
                                           ObjectMapper objectMapper,
                                           InternalApiV2AuditFilter internalApiV2AuditFilter,
                                           CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        .contentTypeOptions(contentType -> {})
                        .xssProtection(xss -> {})
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN
                        ))
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth
                        // Public Auth endpoints
                        .requestMatchers(
                                "/api/auth/login",
                                "/api/auth/logout",
                                "/api/auth/refresh",
                                "/api/auth/refresh-token",
                                "/api/internal/auth/login",
                                "/api/internal/auth/refresh-token",
                                "/api/internal/auth/refresh",
                                "/api/internal/auth/logout",
                                "/api/internal/v2/shares/*/verify",
                                "/api/internal/v2/shares/*/preview",
                                "/api/internal/v2/shares/*/download"
                        ).permitAll()
                        // Session monitoring & heartbeat V2 endpoints
                        .requestMatchers("/api/v2/sessions/heartbeat", "/api/v2/sessions/me", "/api/v2/sessions/me/**").authenticated()
                        .requestMatchers("/api/v2/sessions/**").hasAnyRole("ADMIN", "AGENT")
                        // Cut History V2 endpoints (ADMIN global, AGENT tenant-isolated)
                        .requestMatchers("/api/v2/cut-history/**").hasAnyRole("ADMIN", "AGENT")
                        // Internal client endpoints
                        .requestMatchers("/api/internal/**").hasAnyRole("ADMIN", "AGENT", "USER")
                        // Public Swagger / OpenAPI endpoints
                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**",
                                "/swagger-resources/**",
                                "/webjars/**"
                        ).permitAll()
                        // Actuator health endpoint
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // Danh mục kho mẫu & part (PartLibraryCategory) — hoàn toàn độc lập với Danh mục xe
                        .requestMatchers(HttpMethod.GET, "/api/part-library-categories/**").hasAnyRole("ADMIN", "AGENT", "USER")
                        .requestMatchers("/api/part-library-categories/**").hasRole("ADMIN")
                        // Cây xe 4 cấp (Data Center v2) — toàn bộ API quản trị chỉ cho ADMIN
                        .requestMatchers("/api/vehicle-nodes/**").hasRole("ADMIN")
                        // Kho part file (Data Center v2) — toàn bộ chỉ ADMIN
                        .requestMatchers("/api/admin/files/**").hasRole("ADMIN")
                        // Bản đã lưu của User — toàn bộ chỉ ADMIN
                        .requestMatchers("/api/admin/user-files/**", "/api/admin/v2/user-files/**").hasRole("ADMIN")
                        .requestMatchers("/api/agent/user-files/**", "/api/agent/v2/user-files/**").hasRole("AGENT")
                        // Audit Logs V1 & V2 (ADMIN only)
                        .requestMatchers("/api/audit-logs/**", "/api/admin/audit/v2/**", "/api/admin/v2/audit-logs/**").hasRole("ADMIN")
                        // Thương hiệu đại lý (NGO-165)
                        .requestMatchers("/api/v1/branding").hasAnyRole("ADMIN", "AGENT", "USER")
                        .requestMatchers("/api/v1/profile").hasAnyRole("ADMIN", "AGENT", "USER")
                        // Dealer Logo V2 endpoints (Strict RBAC: me -> AGENT only, {dealerId} -> ADMIN only)
                        .requestMatchers("/api/v2/dealers/me/logo/**").hasRole("AGENT")
                        .requestMatchers("/api/v2/dealers/me/logo").hasRole("AGENT")
                        .requestMatchers("/api/v2/dealers/logo-history").hasAnyRole("ADMIN", "AGENT")
                        .requestMatchers("/api/v2/dealers/*/logo/**").hasRole("ADMIN")
                        .requestMatchers("/api/v2/dealers/*/logo").hasRole("ADMIN")
                        // Dealer endpoints (ADMIN and AGENT)
                        .requestMatchers("/api/dealers/stats", "/api/dealers/generate-code").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/dealers/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/dealers/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/dealers/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/dealers/**").hasRole("ADMIN")
                        .requestMatchers("/api/dealers/**").hasAnyRole("ADMIN", "AGENT")
                        // User management endpoints (ADMIN and AGENT)
                        .requestMatchers("/api/v2/users/**").hasRole("ADMIN")
                        .requestMatchers("/api/users/**").hasAnyRole("ADMIN", "AGENT")
                        // SVG endpoints
                        // F-57 (Q1 chốt 28/09): thợ chỉ lấy nội dung file qua /api/internal/svg-files/* —
                        // nơi phiên bị kiểm theo máy. Để USER tải ở đây là vòng qua giới hạn thiết bị.
                        .requestMatchers(HttpMethod.GET, "/api/svg/*/download", "/api/svg/*/content", "/api/svg/*/preview")
                        .hasAnyRole("ADMIN", "AGENT")
                        .requestMatchers(HttpMethod.POST, "/api/svg/**").hasAnyRole("ADMIN", "AGENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/svg/**").hasAnyRole("ADMIN", "AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/svg/**").hasAnyRole("ADMIN", "AGENT", "USER")
                        // All other endpoints require authentication
                        .anyRequest().authenticated()
                )
                .addFilterBefore(internalApiV2AuditFilter, BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new DeviceSessionFilter(userDeviceService, objectMapper), BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtAuthenticationConverter))
                        .authenticationEntryPoint(unauthorizedHandler)
                )
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(accessDeniedHandler)
                );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:3000,http://localhost:8080,http://localhost:5173,http://127.0.0.1:3000,http://127.0.0.1:5173}") List<String> allowedOrigins
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Authorization", "Content-Disposition", "ETag", "X-Request-ID", "X-Trace-ID"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
