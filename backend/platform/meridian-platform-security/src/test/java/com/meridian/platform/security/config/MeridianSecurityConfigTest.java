package com.meridian.platform.security.config;

import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.jwt.MeridianJwtConverter;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeridianSecurityConfigTest {

    @Test
    void jwtConverterCreatesCurrentPrincipalFromJwtAuthorityClaim() {
        Jwt jwt = jwt("42", "alice", List.of(
                "ROLE_OPERATION",
                "PERMISSION_system:user:list"
        ));

        MeridianAuthenticationToken authentication = new MeridianJwtConverter().convert(jwt);

        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isEqualTo(new CurrentPrincipal(42L, "alice"));
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_OPERATION", "PERMISSION_system:user:list");
        assertThat(authentication.getDetails()).isSameAs(jwt);
    }

    @Test
    void jwtConverterRejectsLegacyAccessTokenWithoutAuthorityClaim() {
        Jwt jwt = jwt("42", "alice", null);

        assertThatThrownBy(() -> new MeridianJwtConverter().convert(jwt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JWT authorities claim is required");
    }

    @Test
    void securityConfigEnablesOfficialSpringMethodSecurity() {
        assertThat(MeridianSecurityConfig.class.isAnnotationPresent(EnableMethodSecurity.class))
                .as("Meridian security must use Spring Security @EnableMethodSecurity")
                .isTrue();
    }

    @Test
    void securityErrorWriterWritesUnifiedForbiddenJson() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new SecurityErrorWriter().writeForbidden(response);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualToIgnoringWhitespace("""
                {"code":"AUTH_1003","message":"Access denied","data":null,"traceId":null}
                """);
    }

    @Test
    void securityBeansUseBcryptAndConfiguredHmacSha256Secret() {
        MeridianSecurityConfig configuration = new MeridianSecurityConfig();
        PasswordEncoder passwordEncoder = configuration.meridianPasswordEncoder();
        JwtProperties properties = new JwtProperties(
                "test-secret-test-secret-test-secret-123456",
                "meridian-framework",
                java.time.Duration.ofSeconds(120),
                java.time.Duration.ofDays(7)
        );
        JwtDecoder decoder = configuration.meridianJwtDecoder(new JwtTokenService(properties));

        assertThat(passwordEncoder.matches("password", passwordEncoder.encode("password"))).isTrue();
        assertThatThrownBy(() -> decoder.decode("not-a-jwt")).isInstanceOf(JwtException.class);
    }

    private Jwt jwt(String subject, String username, List<String> authorities) {
        Instant issuedAt = Instant.parse("2026-01-01T00:00:00Z");
        Instant expiresAt = issuedAt.plusSeconds(120);
        Map<String, Object> claims = new java.util.HashMap<>();
        claims.put("sub", subject);
        claims.put("username", username);
        claims.put("token_use", "access");
        if (authorities != null) {
            claims.put("authorities", authorities);
        }
        return new Jwt(
                "token-value",
                issuedAt,
                expiresAt,
                Map.of("alg", "HS256"),
                claims
        );
    }
}
